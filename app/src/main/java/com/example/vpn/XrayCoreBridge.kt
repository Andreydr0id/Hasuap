package com.example.vpn

import android.content.Context
import com.example.core.LiveLogBuffer
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Manages the bundled native **Xray-core** (`libxray.so` ELF PIE binary extracted into
 * `applicationInfo.nativeLibraryDir` via `useLegacyPackaging = true`).
 *
 * Outbound sockets opened by `libxray.so` inherit our app's Linux UID, which `AndroidPlatformInterface`
 * excludes from the Android VPN TUN (`addDisallowedApplication(packageName)`), so upstream traffic
 * goes directly out the underlying physical interface with zero routing loop.
 */
object XrayCoreBridge {

    private val lock = Any()
    private var process: Process? = null
    private var logThread: Thread? = null
    @Volatile
    private var cachedVersion: String? = null
    @Volatile
    private var activeNodeCount: Int = 0

    fun binaryFile(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, "libxray.so")

    fun isAvailable(context: Context): Boolean {
        val bin = binaryFile(context)
        return bin.exists() && bin.isFile && bin.canExecute()
    }

    fun isRunning(): Boolean = synchronized(lock) {
        process?.isAlive == true
    }

    fun runningNodeCount(): Int = if (isRunning()) activeNodeCount else 0

    fun currentPid(): Long? = synchronized(lock) {
        val proc = process?.takeIf { it.isAlive } ?: return@synchronized null
        val fromMethod = runCatching {
            val m = proc.javaClass.getMethod("pid")
            (m.invoke(proc) as? Number)?.toLong()?.takeIf { it > 0L }
        }.getOrNull()
        if (fromMethod != null) return@synchronized fromMethod
        val fromField = runCatching {
            val f = proc.javaClass.getDeclaredField("pid").apply { isAccessible = true }
            (f.get(proc) as? Number)?.toLong()?.takeIf { it > 0L }
        }.getOrNull()
        if (fromField != null) return@synchronized fromField
        Regex("""pid=(\d+)""").find(proc.toString())?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?.takeIf { it > 0L }
    }

    fun coreVersion(context: Context): String? {
        cachedVersion?.let { return it }
        val bin = binaryFile(context)
        if (!bin.exists() || !bin.canExecute()) return null
        return runCatching {
            val p = ProcessBuilder(bin.absolutePath, "version")
                .redirectErrorStream(true)
                .start()
            val firstLine = try {
                BufferedReader(InputStreamReader(p.inputStream)).use { reader ->
                    reader.readLine().orEmpty().trim()
                }
            } finally {
                runCatching { p.waitFor(1500L, TimeUnit.MILLISECONDS) }
                runCatching { p.destroy() }
                if (runCatching { p.isAlive }.getOrDefault(false)) {
                    runCatching { p.destroyForcibly() }
                }
            }
            // Typical output: "Xray 26.11.9 (Xray, Penetrates Everything.) ..."
            Regex("""Xray\s+([0-9]+\.[0-9]+\.[0-9]+[^\s]*)""")
                .find(firstLine)
                ?.groupValues
                ?.getOrNull(1)
                ?.also { cachedVersion = it }
                ?: firstLine.takeIf { it.isNotBlank() }?.take(32)?.also { cachedVersion = it }
        }.getOrNull()
    }

    fun start(
        context: Context,
        configJson: String,
        readyPort: Int,
        nodeCount: Int = 1
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            stopLocked(quiet = true)

            val bin = binaryFile(context)
            if (!bin.exists()) {
                error("Xray-core binary missing (${bin.absolutePath})")
            }
            if (!bin.canExecute()) {
                runCatching { bin.setExecutable(true) }
            }
            if (!bin.canExecute()) {
                error("Xray-core binary is not executable on this device")
            }

            val xrayDir = File(context.applicationContext.filesDir, "xray").apply { mkdirs() }
            val configFile = File(xrayDir, "active_xray_config.json")
            configFile.writeText(configJson, Charsets.UTF_8)

            val recentOutput = ArrayDeque<String>(12)
            val proc = ProcessBuilder(bin.absolutePath, "run", "-c", configFile.absolutePath)
                .directory(xrayDir)
                .redirectErrorStream(true)
                .apply {
                    environment()["XRAY_LOCATION_ASSET"] = xrayDir.absolutePath
                }
                .start()

            process = proc
            activeNodeCount = nodeCount

            val readerThread = Thread({
                runCatching {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (trimmed.isEmpty()) continue
                            synchronized(recentOutput) {
                                if (recentOutput.size >= 12) recentOutput.removeFirst()
                                recentOutput.addLast(trimmed)
                            }
                            when {
                                trimmed.contains("[Error]", true) ||
                                    trimmed.contains("failed", true) ->
                                    LiveLogBuffer.e("xray-core", trimmed.take(300))
                                trimmed.contains("[Warning]", true) ->
                                    LiveLogBuffer.w("xray-core", trimmed.take(300))
                                else ->
                                    LiveLogBuffer.d("xray-core", trimmed.take(300))
                            }
                        }
                    }
                }
            }, "hasuap-xray-log").apply {
                isDaemon = true
                start()
            }
            logThread = readerThread

            LiveLogBuffer.i(
                "XrayCore",
                "Starting Xray-core ${cachedVersion ?: "26.x"} (nodes=$nodeCount, port=$readyPort)"
            )

            // Wait until the loopback SOCKS5 inbound is listening or process exits prematurely
            val deadline = System.currentTimeMillis() + 4000L
            var listening = false
            while (System.currentTimeMillis() < deadline) {
                if (!proc.isAlive) {
                    val code = runCatching { proc.exitValue() }.getOrDefault(-1)
                    val tail = synchronized(recentOutput) { recentOutput.takeLast(3).joinToString(" | ") }
                    stopLocked(quiet = true)
                    error("Xray-core exited ($code): ${tail.ifBlank { "check server configuration" }}")
                }
                if (readyPort in 1..65535 && isLoopbackPortOpen(readyPort)) {
                    listening = true
                    break
                }
                try {
                    Thread.sleep(60L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }

            if (!proc.isAlive) {
                val tail = synchronized(recentOutput) { recentOutput.takeLast(3).joinToString(" | ") }
                stopLocked(quiet = true)
                error("Xray-core terminated during startup: ${tail.ifBlank { "unknown error" }}")
            }

            if (listening) {
                LiveLogBuffer.i("XrayCore", "Xray-core ready on 127.0.0.1:$readyPort")
            } else {
                LiveLogBuffer.w("XrayCore", "Xray-core process alive; continuing before port $readyPort check completed")
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked(quiet = false)
        }
    }

    private fun stopLocked(quiet: Boolean) {
        val proc = process ?: return
        process = null
        activeNodeCount = 0
        runCatching { proc.destroy() }
        val exited = runCatching { proc.waitFor(450L, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (!exited) {
            runCatching { proc.destroyForcibly() }
            runCatching { proc.waitFor(250L, TimeUnit.MILLISECONDS) }
        }
        runCatching { logThread?.interrupt() }
        logThread = null
        if (!quiet) {
            LiveLogBuffer.i("XrayCore", "Native Xray-core stopped")
        }
    }

    private fun isLoopbackPortOpen(port: Int): Boolean =
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 150)
                true
            }
        }.getOrDefault(false)
}
