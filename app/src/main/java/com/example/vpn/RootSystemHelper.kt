package com.example.vpn

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.core.LiveLogBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit

data class RootActionResult(
    val success: Boolean,
    val detail: String = ""
)

data class RootProbeStatus(
    val checked: Boolean = false,
    val checking: Boolean = false,
    val granted: Boolean = false,
    val vpnIconHidden: Boolean? = null,
    val summary: String = ""
)

/**
 * Provides both standard zero-permission Android system helpers (battery optimization check,
 * Settings shortcuts, local LAN IP discovery) and strictly allowlisted optional Root (`su`)
 * commands for hiding connections and protecting the VPN process from LMK/Doze eviction.
 *
 * Security invariant: every interpolated token (`packageName`, `port`, `pid`, `icon_blacklist`)
 * is validated against a strict regex / numeric range before building the shell command.
 */
object RootSystemHelper {

    private val PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]{3,128}$")
    private val BLACKLIST_TOKEN_REGEX = Regex("^[a-z0-9_]{1,32}$")

    // --- Non-root Android system helpers (Play-policy compliant, zero special permissions) ---

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val primary = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(primary) }.isSuccess) {
            return true
        }
        return openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun openNotificationChannelSettings(context: Context, channelId: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelIntent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(channelIntent) }.isSuccess) {
                return true
            }
            val appNotifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(appNotifIntent) }.isSuccess) {
                return true
            }
        }
        return openAppDetailsSettings(context)
    }

    fun openSystemVpnSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun getLocalLanIpv4(): String? = runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
        while (ifaces.hasMoreElements()) {
            val nif = ifaces.nextElement()
            val name = nif.name.orEmpty().lowercase()
            if (!nif.isUp || nif.isLoopback || name.startsWith("tun") || name.startsWith("dummy")) continue
            val addrs = nif.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val host = addr.hostAddress
                    if (!host.isNullOrBlank() && !host.startsWith("172.19.0.")) {
                        return@runCatching host
                    }
                }
            }
        }
        null
    }.getOrNull()

    // --- Strictly allowlisted Root (`su`) actions ---

    suspend fun probeRoot(): RootProbeStatus = withContext(Dispatchers.IO) {
        val (ok, output) = runSu("id", timeoutMs = 4500L)
        val isRoot = ok && output.contains("uid=0")
        val iconHidden = if (isRoot) readVpnIconHiddenBlocking() else null
        if (isRoot) {
            LiveLogBuffer.i("Root", "Root access granted (${output.lineSequence().firstOrNull().orEmpty().take(64)})")
        } else {
            LiveLogBuffer.d("Root", "Root access unavailable: ${output.take(100)}")
        }
        RootProbeStatus(
            checked = true,
            checking = false,
            granted = isRoot,
            vpnIconHidden = iconHidden,
            summary = if (isRoot) "uid=0" else output.take(80)
        )
    }

    fun applyGlobalHttpProxyBlocking(port: Int): RootActionResult {
        if (port !in 1024..65535) {
            return RootActionResult(false, "Invalid port")
        }
        val (ok, out) = runSu("settings put global http_proxy 127.0.0.1:$port")
        if (ok) {
            LiveLogBuffer.i("Root", "Applied global HTTP proxy -> 127.0.0.1:$port")
        } else {
            LiveLogBuffer.w("Root", "Failed to apply global HTTP proxy: $out")
        }
        return RootActionResult(ok, out)
    }

    fun clearGlobalHttpProxyBlocking(): RootActionResult {
        val (ok, out) = runSu("settings put global http_proxy :0 && settings delete global http_proxy")
        if (ok) {
            LiveLogBuffer.i("Root", "Cleared global HTTP proxy")
        } else {
            LiveLogBuffer.w("Root", "Failed to clear global HTTP proxy: $out")
        }
        return RootActionResult(ok, out)
    }

    suspend fun clearGlobalHttpProxy(): RootActionResult = withContext(Dispatchers.IO) {
        clearGlobalHttpProxyBlocking()
    }

    suspend fun setVpnIconHidden(hide: Boolean): RootActionResult = withContext(Dispatchers.IO) {
        val (readOk, raw) = runSu("settings get secure icon_blacklist")
        if (!readOk) {
            return@withContext RootActionResult(false, raw)
        }
        val cleanRaw = raw.trim()
        val tokens = if (cleanRaw.isBlank() || cleanRaw.equals("null", ignoreCase = true)) {
            mutableListOf()
        } else {
            cleanRaw.split(',')
                .map { it.trim().lowercase() }
                .filter { BLACKLIST_TOKEN_REGEX.matches(it) }
                .distinct()
                .toMutableList()
        }
        if (hide) {
            if ("vpn" !in tokens) tokens.add("vpn")
        } else {
            tokens.removeAll { it == "vpn" }
        }
        val cmd = if (tokens.isEmpty()) {
            "settings delete secure icon_blacklist"
        } else {
            "settings put secure icon_blacklist ${tokens.joinToString(",")}"
        }
        val (writeOk, writeOut) = runSu(cmd)
        if (writeOk) {
            LiveLogBuffer.i("Root", if (hide) "Hidden status bar VPN icon" else "Restored status bar VPN icon")
        } else {
            LiveLogBuffer.w("Root", "icon_blacklist update failed: $writeOut")
        }
        RootActionResult(writeOk, writeOut)
    }

    suspend fun setDozeWhitelist(packageName: String, allow: Boolean): RootActionResult =
        withContext(Dispatchers.IO) {
            if (!PACKAGE_REGEX.matches(packageName)) {
                return@withContext RootActionResult(false, "Invalid package name")
            }
            val op = if (allow) "+" else "-"
            val (ok, out) = runSu("dumpsys deviceidle whitelist $op$packageName")
            if (ok) {
                LiveLogBuffer.i("Root", "Doze whitelist $op$packageName applied")
            } else {
                LiveLogBuffer.w("Root", "Doze whitelist failed: $out")
            }
            RootActionResult(ok, out)
        }

    suspend fun setBackgroundUnrestricted(packageName: String, allow: Boolean): RootActionResult =
        withContext(Dispatchers.IO) {
            if (!PACKAGE_REGEX.matches(packageName)) {
                return@withContext RootActionResult(false, "Invalid package name")
            }
            val cmd = if (allow) {
                "cmd appops set $packageName RUN_IN_BACKGROUND allow && " +
                    "cmd appops set $packageName RUN_ANY_IN_BACKGROUND allow && " +
                    "am set-standby-bucket $packageName active"
            } else {
                "cmd appops set $packageName RUN_IN_BACKGROUND default && " +
                    "cmd appops set $packageName RUN_ANY_IN_BACKGROUND default"
            }
            val (ok, out) = runSu(cmd)
            if (ok) {
                LiveLogBuffer.i(
                    "Root",
                    if (allow) "Set background AppOps=allow & standby bucket=active"
                    else "Restored default background AppOps"
                )
            } else {
                LiveLogBuffer.w("Root", "Background AppOps update failed: $out")
            }
            RootActionResult(ok, out)
        }

    fun applyOomProtectBlocking(appPid: Int, xrayPid: Long?): RootActionResult {
        if (appPid <= 0) return RootActionResult(false, "Invalid PID")
        val cmds = mutableListOf("echo -900 > /proc/$appPid/oom_score_adj")
        if (xrayPid != null && xrayPid > 0L) {
            cmds.add("echo -900 > /proc/$xrayPid/oom_score_adj")
        }
        val (ok, out) = runSu(cmds.joinToString(" ; "))
        if (ok) {
            LiveLogBuffer.i(
                "Root",
                "Applied oom_score_adj=-900 (pid=$appPid${if (xrayPid != null && xrayPid > 0) ", xray=$xrayPid" else ""})"
            )
        } else {
            LiveLogBuffer.w("Root", "oom_score_adj failed: $out")
        }
        return RootActionResult(ok, out)
    }

    suspend fun applyOomProtect(appPid: Int, xrayPid: Long?): RootActionResult =
        withContext(Dispatchers.IO) {
            applyOomProtectBlocking(appPid, xrayPid)
        }

    private fun readVpnIconHiddenBlocking(): Boolean? {
        val (ok, raw) = runSu("settings get secure icon_blacklist", timeoutMs = 2500L)
        if (!ok) return null
        val clean = raw.trim()
        if (clean.isBlank() || clean.equals("null", ignoreCase = true)) return false
        return clean.split(',').any { it.trim().equals("vpn", ignoreCase = true) }
    }

    private fun runSu(command: String, timeoutMs: Long = 4000L): Pair<Boolean, String> {
        var proc: Process? = null
        return try {
            proc = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val outBuilder = StringBuilder()
            val readerThread = Thread {
                runCatching {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                        val buf = CharArray(512)
                        while (true) {
                            val n = reader.read(buf)
                            if (n <= 0) break
                            if (outBuilder.length < 1024) {
                                outBuilder.append(buf, 0, n.coerceAtMost(1024 - outBuilder.length))
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val finished = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return false to "timeout"
            }
            readerThread.join(300L)
            val exitCode = proc.exitValue()
            (exitCode == 0) to outBuilder.toString().trim()
        } catch (e: Exception) {
            false to (e.message?.take(120) ?: "su unavailable")
        } finally {
            runCatching { proc?.destroy() }
        }
    }
}
