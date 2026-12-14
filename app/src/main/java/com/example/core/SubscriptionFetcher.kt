package com.example.core

import com.example.data.HwidConfig
import com.example.model.VpnProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class FetchedSubscription(
    val title: String?,
    val profiles: List<VpnProfile>,
    val uploadBytes: Long,
    val downloadBytes: Long,
    val totalBytes: Long,
    val expireEpochSec: Long,
    val updateIntervalHours: Int?,
    val webPageUrl: String? = null
)

object SubscriptionFetcher {
    private const val MAX_BODY_BYTES = 8 * 1024 * 1024

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetch(
        url: String,
        subscriptionId: String? = null,
        hwidConfig: HwidConfig = HwidConfig()
    ): Result<FetchedSubscription> =
        withContext(Dispatchers.IO) {
            runCatching {
                val headers = hwidConfig.buildHeadersMap()
                val hwidNote = if (hwidConfig.enabled && headers.containsKey("x-hwid")) {
                    "hwid=on (${hwidConfig.maskedHwid()})"
                } else {
                    "hwid=off"
                }
                LiveLogBuffer.i("SubFetch", "Fetching subscription: ${url.take(64)}… [$hwidNote]")
                val reqBuilder = Request.Builder().url(url.trim())
                headers.forEach { (k, v) ->
                    if (v.isNotBlank()) reqBuilder.header(k, v)
                }
                val request = reqBuilder.build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code} ${response.message}")
                    }
                    val body = readBoundedBody(response.body, MAX_BODY_BYTES)
                    val userInfo = response.header("subscription-userinfo")
                        ?: response.header("Subscription-Userinfo")
                    val rawTitle = response.header("profile-title")
                        ?: response.header("Profile-Title")
                    val rawInterval = response.header("profile-update-interval")
                        ?: response.header("Profile-Update-Interval")
                    val rawWebPage = response.header("profile-web-page-url")
                        ?: response.header("Profile-Web-Page-Url")
                        ?: response.header("support-url")
                        ?: response.header("Support-Url")

                    val parsedTitle = parseProfileTitle(rawTitle)
                    val parsedWebUrl = parseWebPageUrl(rawWebPage)
                    val (up, down, total, expire) = parseUserInfo(userInfo)
                    val profiles = UriParser.parseBulk(body, subscriptionId)

                    LiveLogBuffer.i("SubFetch", "Parsed ${profiles.size} nodes from subscription (${parsedTitle ?: "untitled"})")
                    FetchedSubscription(
                        title = parsedTitle,
                        profiles = profiles,
                        uploadBytes = up,
                        downloadBytes = down,
                        totalBytes = total,
                        expireEpochSec = expire,
                        updateIntervalHours = rawInterval?.trim()?.toIntOrNull()?.coerceIn(1, 720),
                        webPageUrl = parsedWebUrl
                    )
                }
            }.onFailure { err ->
                LiveLogBuffer.e("SubFetch", "Failed to fetch subscription: ${err.message}")
            }
        }

    internal fun parseWebPageUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        val decoded = if (t.startsWith("base64:", ignoreCase = true)) {
            UriParser.decodeBase64Flexible(t.substringAfter(":"))?.trim()
        } else {
            t
        } ?: return null
        val lower = decoded.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return null
        return decoded.take(2048)
    }

    private fun parseProfileTitle(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        return if (t.startsWith("base64:", ignoreCase = true)) {
            UriParser.decodeBase64Flexible(t.substringAfter(":"))?.trim()?.take(160)
        } else {
            t.take(160)
        }
    }

    private fun parseUserInfo(header: String?): QuotaTuple {
        if (header.isNullOrBlank()) return QuotaTuple(0, 0, 0, 0)
        var up = 0L
        var down = 0L
        var total = 0L
        var expire = 0L
        header.split(";").forEach { part ->
            val kv = part.trim().split("=", limit = 2)
            if (kv.size == 2) {
                val value = kv[1].trim().toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
                when (kv[0].trim().lowercase()) {
                    "upload" -> up = value
                    "download" -> down = value
                    "total" -> total = value
                    "expire" -> expire = value
                }
            }
        }
        return QuotaTuple(up, down, total, expire)
    }

    private fun readBoundedBody(body: ResponseBody?, maxBytes: Int): String {
        if (body == null) return ""
        val declared = body.contentLength()
        if (declared > maxBytes) {
            error("Subscription response too large ($declared bytes)")
        }
        val stream = body.byteStream()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) {
                error("Subscription response exceeds ${maxBytes / (1024 * 1024)} MB limit")
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    private data class QuotaTuple(val up: Long, val down: Long, val total: Long, val expire: Long)
}
