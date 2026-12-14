package com.example.core

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.model.AutoSelectConfig
import com.example.model.LogEntry
import com.example.model.RoutingFlags
import com.example.model.RoutingRule
import com.example.model.Subscription
import com.example.model.TlsTricksConfig
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportedBackupBundle(
    val profiles: List<VpnProfile> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val rules: List<RoutingRule> = emptyList(),
    val settings: TunnelSettings? = null
)

object ConfigBackupManager {

    suspend fun exportText(context: Context, uri: Uri, content: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Unable to open output stream")
                LiveLogBuffer.i("Backup", "Exported ${content.length} chars to $uri")
            }.onFailure {
                LiveLogBuffer.e("Backup", "Export failed: ${it.message}")
            }
        }

    fun buildUriList(profiles: List<VpnProfile>, asBase64: Boolean): String {
        val lines = profiles.joinToString("\n") { p ->
            p.rawUri.ifBlank { UriParser.buildUri(p) }
        }
        return if (asBase64) {
            Base64.encodeToString(lines.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        } else lines
    }

    suspend fun exportZipArchive(
        context: Context,
        uri: Uri,
        singBoxJson: String,
        profiles: List<VpnProfile>,
        subscriptions: List<Subscription>,
        rules: List<RoutingRule>,
        settings: TunnelSettings
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
            val manifest = JSONObject().apply {
                put("app", "Hasuap")
                put("formatVersion", 1)
                put("exportedAt", timestamp)
                put("license", "GPL-3.0")
                put("profileCount", profiles.size)
                put("subscriptionCount", subscriptions.size)
                put("routingRuleCount", rules.size)
            }.toString(2)

            val subsJson = JSONArray().apply {
                subscriptions.forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("url", s.url)
                        put("autoUpdateHours", s.autoUpdateHours)
                        put("enabled", s.enabled)
                        put("webPageUrl", s.webPageUrl)
                    })
                }
            }.toString(2)

            val rulesJson = JSONArray().apply {
                rules.forEach { r ->
                    put(JSONObject().apply {
                        put("label", r.label)
                        put("matchType", r.matchType)
                        put("pattern", r.pattern)
                        put("action", r.action)
                        put("enabled", r.enabled)
                        put("priority", r.priority)
                    })
                }
            }.toString(2)

            val settingsJson = serializeSettings(settings).toString(2)
            val uriPlain = buildUriList(profiles, asBase64 = false)
            val uriBase64 = buildUriList(profiles, asBase64 = true)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                ZipOutputStream(out).use { zip ->
                    writeZipEntry(zip, "manifest.json", manifest)
                    writeZipEntry(zip, "sing-box.json", singBoxJson)
                    writeZipEntry(zip, "profiles.txt", uriPlain)
                    writeZipEntry(zip, "profiles_base64.txt", uriBase64)
                    writeZipEntry(zip, "subscriptions.json", subsJson)
                    writeZipEntry(zip, "routing_rules.json", rulesJson)
                    writeZipEntry(zip, "settings.json", settingsJson)
                }
            } ?: error("Unable to open output stream for ZIP")

            LiveLogBuffer.i("Backup", "Exported full ZIP archive (${profiles.size} nodes, ${subscriptions.size} subs, ${rules.size} rules)")
        }.onFailure {
            LiveLogBuffer.e("Backup", "ZIP export failed: ${it.message}")
        }
    }

    suspend fun exportLogs(context: Context, uri: Uri, logs: List<LogEntry>): Result<Unit> =
        exportText(context, uri, LiveLogBuffer.formatAsText(logs))

    private const val MAX_IMPORT_BYTES = 16 * 1024 * 1024
    private const val MAX_ZIP_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_ZIP_TOTAL_BYTES = 24 * 1024 * 1024

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportedBackupBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use {
                    readBoundedBytes(it, MAX_IMPORT_BYTES)
                } ?: error("Unable to read selected file")

                // Detect ZIP magic header (PK\x03\x04)
                if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                    parseZipBackup(bytes)
                } else {
                    val text = String(bytes, Charsets.UTF_8)
                    val profiles = UriParser.parseBulk(text)
                    ImportedBackupBundle(profiles = profiles)
                }
            }.onSuccess { bundle ->
                LiveLogBuffer.i(
                    "Backup",
                    "Imported bundle: ${bundle.profiles.size} nodes, ${bundle.subscriptions.size} subs, ${bundle.rules.size} rules"
                )
            }.onFailure {
                LiveLogBuffer.e("Backup", "Import failed: ${it.message}")
            }
        }

    internal fun parseZipBackup(bytes: ByteArray): ImportedBackupBundle {
        var profilesText: String? = null
        var singBoxText: String? = null
        var subsText: String? = null
        var rulesText: String? = null
        var settingsText: String? = null
        var totalDecompressed = 0

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            var count = 0
            while (entry != null && count < 32) {
                if (!entry.isDirectory) {
                    val remaining = (MAX_ZIP_TOTAL_BYTES - totalDecompressed).coerceAtLeast(0)
                    val cap = minOf(MAX_ZIP_ENTRY_BYTES, remaining)
                    if (cap > 0) {
                        val contentBytes = readBoundedBytes(zis, cap)
                        totalDecompressed += contentBytes.size
                        val content = contentBytes.toString(Charsets.UTF_8)
                        when (entry.name.substringAfterLast('/')) {
                            "profiles.txt" -> profilesText = content
                            "sing-box.json" -> singBoxText = content
                            "subscriptions.json" -> subsText = content
                            "routing_rules.json" -> rulesText = content
                            "settings.json" -> settingsText = content
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
                count++
            }
        }

        val pt = profilesText
        val sbt = singBoxText
        val profiles = when {
            !pt.isNullOrBlank() -> UriParser.parseBulk(pt)
            !sbt.isNullOrBlank() -> UriParser.parseSingBoxJson(sbt)
            else -> emptyList()
        }
        val subs = subsText?.let { parseSubscriptionsJson(it) } ?: emptyList()
        val rules = rulesText?.let { parseRulesJson(it) } ?: emptyList()
        val settings = settingsText?.let { parseSettingsJson(it) }
        return ImportedBackupBundle(profiles, subs, rules, settings)
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) {
                error("File exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun serializeSettings(s: TunnelSettings): JSONObject = JSONObject().apply {
        put("selectionMode", s.selectionMode)
        put("activePreset", s.activePreset)
        put("urlTestEndpoint", s.urlTestEndpoint)
        put("urlTestIntervalSec", s.urlTestIntervalSec)
        put("urlTestToleranceMs", s.urlTestToleranceMs)
        put("autoSelectConfig", JSONObject(s.autoSelectConfig.toMap()))
        put("tlsConfig", JSONObject(s.tlsConfig.toMap()))
        put("warpConfig", JSONObject(s.warpConfig.toMap()))
        put("routingFlags", JSONObject(s.routingFlags.toMap()))
        put("splitTunnelMode", s.splitTunnelMode)
        put("splitTunnelPackages", JSONArray(s.splitTunnelPackages))
        put("dnsRemote", s.dnsRemote)
        put("dnsDirect", s.dnsDirect)
        put("fakeIp", s.fakeIp)
        put("tunStack", s.tunStack)
        put("mtu", s.mtu)
        put("ipv6Mode", s.ipv6Mode)
    }

    private fun parseSubscriptionsJson(text: String): List<Subscription> = runCatching {
        val arr = JSONArray(text)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url")
            if (url.length < 8) return@mapNotNull null
            Subscription(
                name = o.optString("name").ifBlank { "Subscription ${i + 1}" },
                url = url,
                autoUpdateHours = o.optInt("autoUpdateHours", 12),
                enabled = o.optBoolean("enabled", true),
                webPageUrl = o.optString("webPageUrl", "")
            )
        }
    }.getOrDefault(emptyList())

    private fun parseRulesJson(text: String): List<RoutingRule> = runCatching {
        val arr = JSONArray(text)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val pattern = o.optString("pattern")
            if (pattern.isBlank()) return@mapNotNull null
            RoutingRule(
                label = o.optString("label").ifBlank { pattern },
                matchType = o.optString("matchType", "domain_suffix"),
                pattern = pattern,
                action = o.optString("action", "direct"),
                enabled = o.optBoolean("enabled", true),
                priority = o.optInt("priority", 100)
            )
        }
    }.getOrDefault(emptyList())

    private fun parseSettingsJson(text: String): TunnelSettings? = runCatching {
        val o = JSONObject(text)
        val pkgArr = o.optJSONArray("splitTunnelPackages")
        val pkgs = if (pkgArr != null) {
            (0 until pkgArr.length()).mapNotNull { pkgArr.optString(it).takeIf(String::isNotBlank) }.take(300)
        } else emptyList()
        TunnelSettings(
            selectionMode = o.optString("selectionMode", "urltest"),
            activePreset = o.optString("activePreset", "balanced"),
            urlTestEndpoint = o.optString("urlTestEndpoint", "https://www.gstatic.com/generate_204"),
            urlTestIntervalSec = o.optInt("urlTestIntervalSec", 300),
            urlTestToleranceMs = o.optInt("urlTestToleranceMs", 50),
            autoSelectConfig = AutoSelectConfig.fromMap(o.optJSONObject("autoSelectConfig")?.toKotlinMap()),
            tlsConfig = TlsTricksConfig.fromMap(o.optJSONObject("tlsConfig")?.toKotlinMap()),
            warpConfig = WarpConfig.fromMap(o.optJSONObject("warpConfig")?.toKotlinMap()),
            routingFlags = RoutingFlags.fromMap(o.optJSONObject("routingFlags")?.toKotlinMap()),
            splitTunnelMode = o.optString("splitTunnelMode", "all"),
            splitTunnelPackages = pkgs,
            dnsRemote = o.optString("dnsRemote", "https://1.1.1.1/dns-query"),
            dnsDirect = o.optString("dnsDirect", "https://dns.google/dns-query"),
            fakeIp = o.optBoolean("fakeIp", true),
            tunStack = o.optString("tunStack", "mixed"),
            mtu = o.optInt("mtu", 1400),
            ipv6Mode = o.optString("ipv6Mode", "prefer_ipv4")
        )
    }.getOrNull()

    private fun JSONObject.toKotlinMap(): Map<String, Any?> = buildMap {
        val keys = keys()
        while (keys.hasNext()) {
            val k = keys.next()
            put(k, opt(k))
        }
    }
}
