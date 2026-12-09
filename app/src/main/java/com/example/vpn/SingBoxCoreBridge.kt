package com.example.vpn

import android.content.Context
import com.example.core.LiveLogBuffer
import com.example.core.SingBoxConfigCompiler
import com.example.model.CoreEngineStatus
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.SystemProxyStatus
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Exclave-style bridge to native sing-box `libbox` (`io.nekohasekai.libbox.*`).
 * Manages one-time global `Libbox.setup()`, config validation, dirty `cache.db` recovery,
 * and serialized `CommandServer` lifecycles.
 *
 * Importantly:
 * 1) If `CommandServer.startOrReloadService()` fails mid-startup, libbox leaves its internal
 *    service handle in an invalid state where subsequent calls fail with `os.ErrInvalid`.
 * 2) If a native panic or unclean shutdown happens while `cache.db` (BoltDB) is open, leaving
 *    corrupted `cache.db` on disk causes every subsequent server connection to crash until app data
 *    is wiped. An active-session marker (`.core_active`) lets us detect unclean exits automatically
 *    and purge stale `cache.db*` files before restarting the core.
 */
object SingBoxCoreBridge {

    private const val ACTIVE_MARKER_NAME = ".core_active"

    private val lock = Any()
    private val initialized = AtomicBoolean(false)
    private var commandServer: CommandServer? = null
    private var lastAppContext: Context? = null
    private var cachedVersion: String? = null
    private var stderrFile: File? = null
    @Volatile
    private var desiredMemoryLimit: Boolean = true

    fun <T> withNativeLock(block: () -> T): T = synchronized(lock) { block() }

    private fun workDir(context: Context): File =
        File(context.applicationContext.filesDir, "sing-box").apply { mkdirs() }

    private fun activeMarkerFile(context: Context): File =
        File(workDir(context), ACTIVE_MARKER_NAME)

    fun detectStatus(): CoreEngineStatus {
        return try {
            val ver = coreVersion()
            if (ver != null) CoreEngineStatus.NATIVE_LIBBOX else CoreEngineStatus.CONTROL_PLANE_ONLY
        } catch (_: Throwable) {
            CoreEngineStatus.CONTROL_PLANE_ONLY
        }
    }

    fun coreVersion(): String? {
        cachedVersion?.let { return it }
        return try {
            Libbox.version().also { cachedVersion = it }
        } catch (_: Throwable) {
            null
        }
    }

    fun ensureSetup(context: Context) {
        val appCtx = context.applicationContext
        lastAppContext = appCtx
        if (initialized.get()) return
        synchronized(lock) {
            if (initialized.get()) return
            val baseDir = appCtx.filesDir.apply { mkdirs() }
            val work = File(baseDir, "sing-box").apply { mkdirs() }
            val tempDir = File(appCtx.cacheDir, "sing-box").apply { mkdirs() }

            // Recover from any previous native crash before initializing libbox
            if (commandServer == null) {
                recoverFromDirtyStateLocked(appCtx)
            }

            val stderr = File(tempDir, "stderr.log")
            if (stderr.exists() && stderr.length() > 256L * 1024L) {
                runCatching { stderr.writeText("") }
            }
            stderrFile = stderr

            val options = SetupOptions().apply {
                basePath = baseDir.absolutePath
                workingPath = work.absolutePath
                tempPath = tempDir.absolutePath
                fixAndroidStack = true
                logMaxLines = 500L
                debug = false
            }
            Libbox.setup(options)
            runCatching { Libbox.setMemoryLimit(desiredMemoryLimit) }
            runCatching {
                Libbox.redirectStderr(stderr.absolutePath)
            }
            initialized.set(true)
            LiveLogBuffer.i("SingBoxCore", "Initialized libbox ${coreVersion() ?: "unknown"} (work=${work.name}, memLimit=$desiredMemoryLimit)")
        }
    }

    fun recoverFromDirtyStateIfNeeded(context: Context): Boolean = synchronized(lock) {
        if (commandServer != null) return@synchronized false
        recoverFromDirtyStateLocked(context.applicationContext)
    }

    private fun recoverFromDirtyStateLocked(appCtx: Context): Boolean {
        val marker = activeMarkerFile(appCtx)
        val wasDirty = marker.exists()
        if (wasDirty) {
            LiveLogBuffer.w("SingBoxCore", "Previous sing-box session exited uncleanly; resetting cache.db")
            clearCacheFilesLocked(appCtx)
            runCatching { marker.delete() }
        }
        return wasDirty
    }

    fun clearCacheFiles(context: Context) {
        synchronized(lock) {
            if (commandServer == null) {
                clearCacheFilesLocked(context.applicationContext)
            }
        }
    }

    fun clearRuntimeCache(context: Context) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            commandServer?.let { existing ->
                destroyServerLocked(existing, quiet = true)
            }
            clearCacheFilesLocked(appCtx)
            runCatching { activeMarkerFile(appCtx).delete() }
            SingBoxConfigCompiler.clearCachedRuleSets(appCtx)
        }
    }

    private fun clearCacheFilesLocked(appCtx: Context) {
        val work = workDir(appCtx)
        runCatching {
            work.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("cache.db")) {
                    file.delete()
                }
            }
        }
        runCatching {
            File(appCtx.filesDir, "command.sock").takeIf { it.exists() }?.delete()
        }
    }

    fun applyMemoryLimit(enabled: Boolean) {
        desiredMemoryLimit = enabled
        if (initialized.get()) {
            synchronized(lock) {
                runCatching { Libbox.setMemoryLimit(enabled) }
                    .onSuccess { LiveLogBuffer.d("SingBoxCore", "libbox memory limit -> $enabled") }
            }
        }
    }

    fun checkConfig(configJson: String): Result<Unit> = runCatching {
        Libbox.checkConfig(configJson)
    }

    fun startOrReload(
        context: Context,
        configJson: String,
        platformInterface: PlatformInterface,
        onServiceStop: () -> Unit,
        onServiceReload: () -> Unit,
        forceFresh: Boolean = false
    ): Result<Unit> = runCatching {
        val appCtx = context.applicationContext
        synchronized(lock) {
            ensureSetup(appCtx)

            // Validate config before touching active tunnel so syntax/schema issues fail fast
            Libbox.checkConfig(configJson)

            if (forceFresh) {
                commandServer?.let { existing ->
                    destroyServerLocked(existing, quiet = true)
                    runCatching { activeMarkerFile(appCtx).delete() }
                }
                if (commandServer == null) {
                    clearCacheFilesLocked(appCtx)
                }
            }

            if (commandServer == null) {
                recoverFromDirtyStateLocked(appCtx)
                runCatching {
                    File(appCtx.filesDir, "command.sock").takeIf { it.exists() }?.delete()
                }
            }

            var server = commandServer
            if (server == null) {
                val handler = object : CommandServerHandler {
                    override fun getSystemProxyStatus(): SystemProxyStatus =
                        SystemProxyStatus().apply {
                            available = false
                            enabled = false
                        }

                    override fun serviceReload() {
                        runCatching {
                            LiveLogBuffer.i("SingBoxCore", "Core requested reload")
                            onServiceReload()
                        }
                    }

                    override fun serviceStop() {
                        runCatching {
                            LiveLogBuffer.i("SingBoxCore", "Core requested stop")
                            onServiceStop()
                        }
                    }

                    override fun setSystemProxyEnabled(isEnabled: Boolean) = Unit

                    override fun writeDebugMessage(message: String) {
                        runCatching {
                            val trimmed = message.trim()
                            if (trimmed.isEmpty()) return
                            when {
                                trimmed.contains("ERROR", ignoreCase = true) ||
                                    trimmed.contains("FATAL", ignoreCase = true) ->
                                    LiveLogBuffer.e("sing-box", trimmed)
                                trimmed.contains("WARN", ignoreCase = true) ->
                                    LiveLogBuffer.w("sing-box", trimmed)
                                else ->
                                    LiveLogBuffer.d("sing-box", trimmed)
                            }
                        }
                    }
                }
                server = Libbox.newCommandServer(handler, platformInterface)
                try {
                    server.start()
                } catch (e: Exception) {
                    LiveLogBuffer.w("SingBoxCore", "CommandServer.start() fallback to temp port: ${e.message}")
                    server.startWithTemporaryPort()
                }
                commandServer = server
            }

            LiveLogBuffer.i(
                "SingBoxCore",
                "Starting sing-box ${coreVersion() ?: ""} (config=${configJson.length}B${if (forceFresh) ", fresh" else ""})"
            )
            // Mark session active so any uncatchable native crash triggers cache.db cleanup next launch
            runCatching { activeMarkerFile(appCtx).writeText("1", Charsets.UTF_8) }
            try {
                // Always pass a non-null OverrideOptions to avoid gomobile nil dereference
                server.startOrReloadService(configJson, OverrideOptions())
            } catch (t: Throwable) {
                // Discard the failed CommandServer and any partially-written cache.db immediately so
                // retries start cleanly without `invalid argument` or corrupted bbolt state.
                destroyServerLocked(server, quiet = true)
                clearCacheFilesLocked(appCtx)
                runCatching { activeMarkerFile(appCtx).delete() }
                logRecentStderrIfAny()
                throw t
            }
        }
    }

    fun resetNetwork() {
        synchronized(lock) {
            runCatching { commandServer?.resetNetwork() }
        }
    }

    fun stopCore() {
        synchronized(lock) {
            val server = commandServer
            if (server != null) {
                destroyServerLocked(server, quiet = false)
                LiveLogBuffer.i("SingBoxCore", "Native sing-box core stopped")
            }
            lastAppContext?.let { appCtx ->
                runCatching { activeMarkerFile(appCtx).delete() }
            }
        }
    }

    private fun destroyServerLocked(server: CommandServer, quiet: Boolean) {
        if (commandServer === server) {
            commandServer = null
        }
        runCatching { server.closeService() }
            .onFailure { err ->
                val msg = err.message.orEmpty()
                if (!quiet && !msg.contains("invalid argument", ignoreCase = true)) {
                    LiveLogBuffer.w("SingBoxCore", "closeService notice: $msg")
                }
            }
        runCatching { server.close() }
            .onFailure { err ->
                val msg = err.message.orEmpty()
                if (!quiet && !msg.contains("invalid argument", ignoreCase = true)) {
                    LiveLogBuffer.w("SingBoxCore", "close notice: $msg")
                }
            }
    }

    private fun logRecentStderrIfAny() {
        val file = stderrFile ?: return
        runCatching {
            if (!file.exists()) return
            val len = file.length()
            if (len <= 0L) return
            val readLen = minOf(len, 4096L).toInt()
            val buf = ByteArray(readLen)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek((len - readLen).coerceAtLeast(0L))
                raf.readFully(buf)
            }
            val tail = String(buf, Charsets.UTF_8)
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
                .takeLast(4)
                .joinToString(" | ")
                .trim()
            if (tail.isNotEmpty()) {
                LiveLogBuffer.d("sing-box-stderr", tail.take(400))
            }
        }
    }
}
