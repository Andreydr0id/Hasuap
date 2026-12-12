package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.CancellationSignal
import android.system.ErrnoException
import android.util.Base64
import com.example.model.AutoSelectConfig
import com.example.model.ProtocolType
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.vpn.SingBoxCoreBridge
import com.example.vpn.XrayCoreBridge
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.ExchangeContext
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface

enum class ServerMatchStatus {
    PENDING,
    CHECKING,
    AVAILABLE,
    GEO_BLOCKED,
    BLOCKED
}

data class ServerServiceMatchResult(
    val profile: VpnProfile,
    val status: ServerMatchStatus = ServerMatchStatus.PENDING,
    val latencyMs: Int = -1,
    val httpCode: Int = 0,
    val failReason: ServiceFailReason = ServiceFailReason.NONE,
    val engineTag: String = ""
)

/**
 * Probes real end-to-end HTTPS availability and geo-unblocking of a single [ServiceTarget]
 * through each candidate [VpnProfile] in parallel batches without interrupting any active VPN.
 *
 * - For `VLESS` (including `Reality` / `xHTTP`), `VMess`, `Trojan`, and `Shadowsocks` when the
 *   bundled native `libxray.so` is available, runs an isolated temporary Xray-core subprocess
 *   with one loopback HTTP (`CONNECT`) inbound per node.
 * - For `Hysteria2`, `WireGuard`, `WARP` (or when `libxray.so` is unavailable), spins up an
 *   ephemeral headless `libbox` `CommandServer` on a temporary port with `cache_file` disabled.
 * - Because Hasuap's own Linux UID is excluded from the Android VPN TUN, upstream probe sockets
 *   always traverse the real physical interface directly with zero routing loop.
 * - If a batch fails validation/startup because of one malformed server config, the batch is
 *   automatically bisected so healthy servers are still tested.
 */
object ServiceServerMatcher {

    private const val XRAY_BATCH_SIZE = 16
    private const val SINGBOX_BATCH_SIZE = 12
    private const val XRAY_CONCURRENCY = 6
    private const val SINGBOX_CONCURRENCY = 4
    private const val PROBE_TIMEOUT_MS = 5000
    private const val STARTUP_WAIT_MS = 3800L

    fun orderCandidates(
        profiles: List<VpnProfile>,
        activeProfileId: String?
    ): List<VpnProfile> = profiles.sortedWith(
        compareBy<VpnProfile>(
            { if (it.id == activeProfileId) 0 else 1 },
            {
                when {
                    it.favorite -> 0
                    it.lowPriority -> 2
                    else -> 1
                }
            },
            {
                when {
                    it.lastPingMs in 1..60000 -> it.lastPingMs
                    it.lastPingMs == LatencyProber.PING_UNTESTED -> 90000
                    else -> 99999
                }
            },
            { it.name.lowercase() }
        )
    )

    fun sortResults(results: List<ServerServiceMatchResult>): List<ServerServiceMatchResult> =
        results.sortedWith(
            compareBy<ServerServiceMatchResult>(
                { statusRank(it.status) },
                { if (it.profile.lowPriority) 1 else 0 },
                {
                    when (it.status) {
                        ServerMatchStatus.AVAILABLE,
                        ServerMatchStatus.GEO_BLOCKED ->
                            if (it.latencyMs in 1..60000) it.latencyMs else 99999
                        ServerMatchStatus.CHECKING -> 0
                        ServerMatchStatus.PENDING ->
                            when {
                                it.profile.lastPingMs in 1..60000 -> it.profile.lastPingMs
                                it.profile.lastPingMs == LatencyProber.PING_UNTESTED -> 90000
                                else -> 99999
                            }
                        ServerMatchStatus.BLOCKED -> 99999
                    }
                },
                { it.profile.name.lowercase() }
            )
        )

    private fun statusRank(status: ServerMatchStatus): Int = when (status) {
        ServerMatchStatus.AVAILABLE -> 0
        ServerMatchStatus.CHECKING -> 1
        ServerMatchStatus.GEO_BLOCKED -> 2
        ServerMatchStatus.BLOCKED -> 3
        ServerMatchStatus.PENDING -> 4
    }

    suspend fun matchServers(
        context: Context,
        target: ServiceTarget,
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        activeProfileId: String?,
        onUpdate: (ServerServiceMatchResult) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (profiles.isEmpty()) return@withContext
        val ordered = orderCandidates(profiles, activeProfileId).distinctBy { it.id }
        val xrayAvailable = XrayCoreBridge.isAvailable(context)

        val xrayNodes = mutableListOf<VpnProfile>()
        val singBoxNodes = mutableListOf<VpnProfile>()
        ordered.forEach { p ->
            if (p.id.isBlank() || p.address.isBlank() || p.port !in 1..65535) {
                onUpdate(
                    ServerServiceMatchResult(
                        profile = p,
                        status = ServerMatchStatus.BLOCKED,
                        failReason = ServiceFailReason.CONN_RESET
                    )
                )
            } else if (xrayAvailable && XrayConfigCompiler.isXraySupportedProtocol(p)) {
                xrayNodes.add(p)
            } else {
                singBoxNodes.add(p)
            }
        }

        LiveLogBuffer.i(
            "ServiceMatch",
            "Matching '${target.name}' (${target.host}) across ${ordered.size} server(s) [xray=${xrayNodes.size}, sing-box=${singBoxNodes.size}]"
        )

        for (chunk in xrayNodes.chunked(XRAY_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runXrayBatchWithFallback(context, target, chunk, settings, onUpdate)
        }

        for (chunk in singBoxNodes.chunked(SINGBOX_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runSingBoxBatchWithFallback(context, target, chunk, settings, onUpdate)
        }
    }

    /**
     * Orders candidates for automatic service-targeted connection probing, prioritizing
     * non-lowPriority nodes, user favorites (when enabled), preferred regions, current active node,
     * and lowest known TCP latency so the very first batch is most likely to succeed.
     */
    fun orderServiceAutoCandidates(
        profiles: List<VpnProfile>,
        rules: AutoSelectConfig,
        activeProfileId: String?
    ): List<VpnProfile> {
        val eligible = profiles
            .filter { it.id.isNotBlank() && it.address.isNotBlank() && it.port in 1..65535 && it.protocolEnum != ProtocolType.WARP }
            .distinctBy { it.id }
        if (eligible.isEmpty()) return emptyList()
        val filtered = LatencyProber.filterAutoCandidates(eligible, rules)
        val prefTokens = rules.preferredTokens()
        return filtered.sortedWith(
            compareBy<VpnProfile>(
                { p ->
                    when {
                        p.lowPriority -> 2
                        rules.preferFavorites && p.favorite -> 0
                        else -> 1
                    }
                },
                { p -> if (prefTokens.isNotEmpty() && LatencyProber.matchesAnyToken(p, prefTokens)) 0 else 1 },
                { p -> if (p.id == activeProfileId) 0 else 1 },
                { p ->
                    when {
                        p.lastPingMs in 1..60000 -> p.lastPingMs
                        p.lastPingMs == LatencyProber.PING_UNTESTED -> 90000
                        else -> 99999
                    }
                },
                { it.name.lowercase() }
            )
        )
    }

    /**
     * Picks the best `AVAILABLE` probe result obeying [AutoSelectConfig] priorities (non-lowPriority,
     * favorites, preferred regions, maxPingMs, and lowest end-to-end service latency).
     */
    fun selectBestWorkingResult(
        results: List<ServerServiceMatchResult>,
        rules: AutoSelectConfig
    ): ServerServiceMatchResult? {
        val available = results.filter { it.status == ServerMatchStatus.AVAILABLE }
        if (available.isEmpty()) return null

        var pool = available
        val excluded = rules.excludedTokens()
        if (excluded.isNotEmpty()) {
            pool = pool.filterNot { LatencyProber.matchesAnyToken(it.profile, excluded) }.ifEmpty { pool }
        }
        val nonLow = pool.filterNot { it.profile.lowPriority }
        if (nonLow.isNotEmpty()) pool = nonLow

        if (rules.preferFavorites) {
            val favs = pool.filter { it.profile.favorite }
            if (favs.isNotEmpty()) pool = favs
        }
        val prefTokens = rules.preferredTokens()
        if (prefTokens.isNotEmpty()) {
            val matched = pool.filter { LatencyProber.matchesAnyToken(it.profile, prefTokens) }
            if (matched.isNotEmpty()) pool = matched
        }
        if (rules.maxPingMs > 0) {
            val underCap = pool.filter {
                (it.latencyMs in 1..rules.maxPingMs) || (it.profile.lastPingMs in 1..rules.maxPingMs)
            }
            if (underCap.isNotEmpty()) pool = underCap
        }

        return pool.minWithOrNull(
            compareBy<ServerServiceMatchResult>(
                { if (it.latencyMs in 1..60000) it.latencyMs else 99999 },
                { if (it.profile.lastPingMs in 1..60000) it.profile.lastPingMs else 99999 },
                { it.profile.name.lowercase() }
            )
        )
    }

    /**
     * Fast service-targeted auto-selection probe used on connect: tests prioritized batches and
     * stops early as soon as a batch discovers at least one `AVAILABLE` (non-geo-blocked) server.
     */
    suspend fun findWorkingServersForService(
        context: Context,
        target: ServiceTarget,
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        activeProfileId: String?,
        stopAfterFirstWorkingBatch: Boolean = true
    ): List<ServerServiceMatchResult> = withContext(Dispatchers.IO) {
        val ordered = orderServiceAutoCandidates(profiles, settings.autoSelectConfig, activeProfileId)
        if (ordered.isEmpty()) return@withContext emptyList()

        val xrayAvailable = XrayCoreBridge.isAvailable(context)
        val xrayNodes = mutableListOf<VpnProfile>()
        val singBoxNodes = mutableListOf<VpnProfile>()
        ordered.forEach { p ->
            if (xrayAvailable && XrayConfigCompiler.isXraySupportedProtocol(p)) {
                xrayNodes.add(p)
            } else {
                singBoxNodes.add(p)
            }
        }

        LiveLogBuffer.i(
            "ServiceMatch",
            "Auto-picking '${target.name}' (${target.host}) across ${ordered.size} candidate(s) [xray=${xrayNodes.size}, sing-box=${singBoxNodes.size}]"
        )

        val collected = java.util.Collections.synchronizedMap(LinkedHashMap<String, ServerServiceMatchResult>())
        val recordUpdate: (ServerServiceMatchResult) -> Unit = { item ->
            if (item.status != ServerMatchStatus.CHECKING && item.status != ServerMatchStatus.PENDING) {
                collected[item.profile.id] = item
            }
        }

        for (chunk in xrayNodes.chunked(XRAY_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runXrayBatchWithFallback(context, target, chunk, settings, recordUpdate)
            if (stopAfterFirstWorkingBatch && collected.values.any { it.status == ServerMatchStatus.AVAILABLE }) {
                return@withContext sortResults(collected.values.toList())
            }
        }

        for (chunk in singBoxNodes.chunked(SINGBOX_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runSingBoxBatchWithFallback(context, target, chunk, settings, recordUpdate)
            if (stopAfterFirstWorkingBatch && collected.values.any { it.status == ServerMatchStatus.AVAILABLE }) {
                return@withContext sortResults(collected.values.toList())
            }
        }

        sortResults(collected.values.toList())
    }

    private suspend fun runXrayBatchWithFallback(
        context: Context,
        target: ServiceTarget,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        onUpdate: (ServerServiceMatchResult) -> Unit
    ) {
        currentCoroutineContext().ensureActive()
        val started = runXrayBatch(context, target, batch, settings, onUpdate)
        if (!started) {
            if (batch.size > 1) {
                val mid = batch.size / 2
                LiveLogBuffer.w("ServiceMatch", "Xray probe batch (${batch.size}) failed startup; bisecting")
                runXrayBatchWithFallback(context, target, batch.subList(0, mid), settings, onUpdate)
                runXrayBatchWithFallback(context, target, batch.subList(mid, batch.size), settings, onUpdate)
            } else {
                val single = batch.first()
                onUpdate(
                    ServerServiceMatchResult(
                        profile = single,
                        status = ServerMatchStatus.BLOCKED,
                        failReason = ServiceFailReason.CONN_RESET,
                        engineTag = "xray"
                    )
                )
            }
        }
    }

    private suspend fun runXrayBatch(
        context: Context,
        target: ServiceTarget,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        onUpdate: (ServerServiceMatchResult) -> Unit
    ): Boolean {
        val compiled = XrayConfigCompiler.compileHttpProbeBatch(batch, settings.tlsConfig)
            ?: return false
        val bin = XrayCoreBridge.binaryFile(context)
        if (!bin.exists()) return false
        if (!bin.canExecute()) runCatching { bin.setExecutable(true) }
        if (!bin.canExecute()) return false

        val probeDir = File(context.applicationContext.cacheDir, "xray-probe").apply { mkdirs() }
        val cfgFile = File(probeDir, "probe_${System.nanoTime()}.json")
        var proc: Process? = null
        var drainThread: Thread? = null

        return try {
            cfgFile.writeText(compiled.configJson, Charsets.UTF_8)
            val errTail = ArrayDeque<String>(6)
            proc = ProcessBuilder(bin.absolutePath, "run", "-c", cfgFile.absolutePath)
                .directory(probeDir)
                .redirectErrorStream(true)
                .apply {
                    environment()["XRAY_LOCATION_ASSET"] =
                        File(context.applicationContext.filesDir, "xray").absolutePath
                }
                .start()

            val activeProc = proc
            drainThread = Thread({
                runCatching {
                    BufferedReader(InputStreamReader(activeProc.inputStream)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            val t = line.trim()
                            if (t.isNotEmpty()) {
                                synchronized(errTail) {
                                    if (errTail.size >= 6) errTail.removeFirst()
                                    errTail.addLast(t)
                                }
                            }
                        }
                    }
                }
            }, "hasuap-xray-probe-drain").apply {
                isDaemon = true
                start()
            }

            val firstPort = compiled.ports.first()
            val ready = awaitLoopbackPort(firstPort) {
                if (!activeProc.isAlive) {
                    val tail = synchronized(errTail) { errTail.takeLast(2).joinToString(" | ") }
                    LiveLogBuffer.w("ServiceMatch", "Xray probe exited early: $tail")
                    false
                } else {
                    true
                }
            }
            if (!ready) return false

            probeBatchPorts(
                target = target,
                batch = batch,
                portByProfileId = compiled.portByProfileId,
                concurrency = XRAY_CONCURRENCY,
                engineTag = "xray",
                onUpdate = onUpdate
            )
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            LiveLogBuffer.w("ServiceMatch", "Xray probe error: ${t.message}")
            false
        } finally {
            stopXrayProcessSafely(proc, drainThread, cfgFile)
        }
    }

    private suspend fun runSingBoxBatchWithFallback(
        context: Context,
        target: ServiceTarget,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        onUpdate: (ServerServiceMatchResult) -> Unit
    ) {
        currentCoroutineContext().ensureActive()
        val started = runSingBoxBatch(context, target, batch, settings, onUpdate)
        if (!started) {
            if (batch.size > 1) {
                val mid = batch.size / 2
                LiveLogBuffer.w("ServiceMatch", "sing-box probe batch (${batch.size}) failed startup; bisecting")
                runSingBoxBatchWithFallback(context, target, batch.subList(0, mid), settings, onUpdate)
                runSingBoxBatchWithFallback(context, target, batch.subList(mid, batch.size), settings, onUpdate)
            } else {
                val single = batch.first()
                onUpdate(
                    ServerServiceMatchResult(
                        profile = single,
                        status = ServerMatchStatus.BLOCKED,
                        failReason = ServiceFailReason.CONN_RESET,
                        engineTag = "sing-box"
                    )
                )
            }
        }
    }

    private suspend fun runSingBoxBatch(
        context: Context,
        target: ServiceTarget,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        onUpdate: (ServerServiceMatchResult) -> Unit
    ): Boolean {
        val compiled = SingBoxConfigCompiler.compileProbeBatch(
            profiles = batch,
            tlsConfig = settings.tlsConfig,
            dnsRemote = settings.dnsRemote
        ) ?: return false

        // Mark any skipped invalid nodes immediately
        if (compiled.skippedIds.isNotEmpty()) {
            val skippedSet = compiled.skippedIds.toSet()
            batch.filter { it.id in skippedSet }.forEach { p ->
                onUpdate(
                    ServerServiceMatchResult(
                        profile = p,
                        status = ServerMatchStatus.BLOCKED,
                        failReason = ServiceFailReason.CONN_RESET,
                        engineTag = "sing-box"
                    )
                )
            }
        }

        val activeNodes = batch.filter { it.id in compiled.portByProfileId }
        if (activeNodes.isEmpty()) return true

        var server: CommandServer? = null
        var platform: HeadlessProbePlatformInterface? = null

        return try {
            val pi = HeadlessProbePlatformInterface(context.applicationContext)
            platform = pi

            SingBoxCoreBridge.withNativeLock {
                SingBoxCoreBridge.ensureSetup(context)
                Libbox.checkConfig(compiled.json)

                val handler = object : CommandServerHandler {
                    override fun getSystemProxyStatus(): SystemProxyStatus =
                        SystemProxyStatus().apply { available = false; enabled = false }
                    override fun serviceReload() = Unit
                    override fun serviceStop() = Unit
                    override fun setSystemProxyEnabled(isEnabled: Boolean) = Unit
                    override fun writeDebugMessage(message: String) = Unit
                }

                val cmdServer = Libbox.newCommandServer(handler, pi)
                server = cmdServer
                try {
                    cmdServer.startWithTemporaryPort()
                    cmdServer.startOrReloadService(compiled.json, OverrideOptions())
                } catch (t: Throwable) {
                    server = null
                    runCatching { cmdServer.closeService() }
                    runCatching { cmdServer.close() }
                    throw t
                }
            }

            val firstPort = compiled.ports.first()
            if (!awaitLoopbackPort(firstPort)) return false

            probeBatchPorts(
                target = target,
                batch = activeNodes,
                portByProfileId = compiled.portByProfileId,
                concurrency = SINGBOX_CONCURRENCY,
                engineTag = "sing-box",
                onUpdate = onUpdate
            )
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            LiveLogBuffer.w("ServiceMatch", "sing-box probe error: ${t.message}")
            false
        } finally {
            closeHeadlessSingBox(server, platform)
        }
    }

    private suspend fun probeBatchPorts(
        target: ServiceTarget,
        batch: List<VpnProfile>,
        portByProfileId: Map<String, Int>,
        concurrency: Int,
        engineTag: String,
        onUpdate: (ServerServiceMatchResult) -> Unit
    ) = coroutineScope {
        val gate = Semaphore(concurrency)
        batch.map { profile ->
            async(Dispatchers.IO) {
                val port = portByProfileId[profile.id]
                if (port == null || port !in 1..65535) {
                    onUpdate(
                        ServerServiceMatchResult(
                            profile = profile,
                            status = ServerMatchStatus.BLOCKED,
                            failReason = ServiceFailReason.CONN_RESET,
                            engineTag = engineTag
                        )
                    )
                    return@async
                }
                gate.withPermit {
                    currentCoroutineContext().ensureActive()
                    onUpdate(
                        ServerServiceMatchResult(
                            profile = profile,
                            status = ServerMatchStatus.CHECKING,
                            engineTag = engineTag
                        )
                    )
                    val check = ServiceReachabilityChecker.checkSingle(
                        target = target,
                        useTunnelProxy = true,
                        proxyPort = port,
                        timeoutMs = PROBE_TIMEOUT_MS
                    )
                    val mappedStatus = when (check.status) {
                        ServiceCheckStatus.AVAILABLE -> ServerMatchStatus.AVAILABLE
                        ServiceCheckStatus.GEO_BLOCKED -> ServerMatchStatus.GEO_BLOCKED
                        ServiceCheckStatus.BLOCKED,
                        ServiceCheckStatus.IDLE,
                        ServiceCheckStatus.CHECKING -> ServerMatchStatus.BLOCKED
                    }
                    onUpdate(
                        ServerServiceMatchResult(
                            profile = profile,
                            status = mappedStatus,
                            latencyMs = check.latencyMs,
                            httpCode = check.httpCode,
                            failReason = check.failReason,
                            engineTag = engineTag
                        )
                    )
                }
            }
        }.awaitAll()
    }

    /**
     * Spins up a short-lived loopback HTTP proxy through the best candidate non-WARP server
     * (using Xray-core or headless libbox) so outbound control calls such as WARP key registration
     * can traverse a working proxy even when the main VPN tunnel is not yet connected.
     */
    suspend fun <T> withTemporaryProxy(
        context: Context,
        candidates: List<VpnProfile>,
        settings: TunnelSettings,
        activeProfileId: String? = null,
        maxAttempts: Int = 3,
        block: suspend (proxyPort: Int, node: VpnProfile) -> Result<T>
    ): Result<T>? = withContext(Dispatchers.IO) {
        val eligible = orderCandidates(
            profiles = candidates.filter {
                it.id.isNotBlank() &&
                    it.address.isNotBlank() &&
                    it.port in 1..65535 &&
                    it.protocolEnum != ProtocolType.WARP
            }.distinctBy { it.id },
            activeProfileId = activeProfileId
        ).take(maxAttempts)

        if (eligible.isEmpty()) return@withContext null

        val xrayAvailable = XrayCoreBridge.isAvailable(context)
        var lastFailure: Result<T>? = null

        for (node in eligible) {
            currentCoroutineContext().ensureActive()
            val attempt = if (xrayAvailable && XrayConfigCompiler.isXraySupportedProtocol(node)) {
                runSingleXrayProxy(context, node, settings, block)
            } else {
                runSingleSingBoxProxy(context, node, settings, block)
            }
            if (attempt != null) {
                if (attempt.isSuccess) return@withContext attempt
                lastFailure = attempt
            }
        }
        lastFailure
    }

    private suspend fun <T> runSingleXrayProxy(
        context: Context,
        node: VpnProfile,
        settings: TunnelSettings,
        block: suspend (Int, VpnProfile) -> Result<T>
    ): Result<T>? {
        val compiled = XrayConfigCompiler.compileHttpProbeBatch(listOf(node), settings.tlsConfig)
            ?: return null
        val port = compiled.portByProfileId[node.id] ?: return null
        val bin = XrayCoreBridge.binaryFile(context)
        if (!bin.exists()) return null
        if (!bin.canExecute()) runCatching { bin.setExecutable(true) }
        if (!bin.canExecute()) return null

        val probeDir = File(context.applicationContext.cacheDir, "xray-probe").apply { mkdirs() }
        val cfgFile = File(probeDir, "warp_reg_${System.nanoTime()}.json")
        var proc: Process? = null
        var drainThread: Thread? = null

        return try {
            cfgFile.writeText(compiled.configJson, Charsets.UTF_8)
            proc = ProcessBuilder(bin.absolutePath, "run", "-c", cfgFile.absolutePath)
                .directory(probeDir)
                .redirectErrorStream(true)
                .apply {
                    environment()["XRAY_LOCATION_ASSET"] =
                        File(context.applicationContext.filesDir, "xray").absolutePath
                }
                .start()

            val activeProc = proc
            drainThread = Thread({
                runCatching {
                    BufferedReader(InputStreamReader(activeProc.inputStream)).use { reader ->
                        while (reader.readLine() != null) {
                            // drain stdout/stderr to avoid pipe stalls
                        }
                    }
                }
            }, "hasuap-warp-xray-drain").apply {
                isDaemon = true
                start()
            }

            if (!awaitLoopbackPort(port) { activeProc.isAlive }) return null

            block(port, node)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            stopXrayProcessSafely(proc, drainThread, cfgFile)
        }
    }

    private suspend fun <T> runSingleSingBoxProxy(
        context: Context,
        node: VpnProfile,
        settings: TunnelSettings,
        block: suspend (Int, VpnProfile) -> Result<T>
    ): Result<T>? {
        val compiled = SingBoxConfigCompiler.compileProbeBatch(
            profiles = listOf(node),
            tlsConfig = settings.tlsConfig,
            dnsRemote = settings.dnsRemote
        ) ?: return null
        val port = compiled.portByProfileId[node.id] ?: return null

        var server: CommandServer? = null
        var platform: HeadlessProbePlatformInterface? = null
        return try {
            val pi = HeadlessProbePlatformInterface(context.applicationContext)
            platform = pi

            SingBoxCoreBridge.withNativeLock {
                SingBoxCoreBridge.ensureSetup(context)
                Libbox.checkConfig(compiled.json)

                val handler = object : CommandServerHandler {
                    override fun getSystemProxyStatus(): SystemProxyStatus =
                        SystemProxyStatus().apply { available = false; enabled = false }
                    override fun serviceReload() = Unit
                    override fun serviceStop() = Unit
                    override fun setSystemProxyEnabled(isEnabled: Boolean) = Unit
                    override fun writeDebugMessage(message: String) = Unit
                }

                val cmdServer = Libbox.newCommandServer(handler, pi)
                server = cmdServer
                try {
                    cmdServer.startWithTemporaryPort()
                    cmdServer.startOrReloadService(compiled.json, OverrideOptions())
                } catch (t: Throwable) {
                    server = null
                    runCatching { cmdServer.closeService() }
                    runCatching { cmdServer.close() }
                    throw t
                }
            }

            if (!awaitLoopbackPort(port)) return null

            block(port, node)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            closeHeadlessSingBox(server, platform)
        }
    }

    private suspend fun awaitLoopbackPort(
        port: Int,
        stillAlive: () -> Boolean = { true }
    ): Boolean {
        val deadline = System.currentTimeMillis() + STARTUP_WAIT_MS
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            if (!stillAlive()) return false
            if (isLoopbackPortOpen(port)) return true
            delay(50L)
        }
        return false
    }

    private suspend fun stopXrayProcessSafely(
        proc: Process?,
        drainThread: Thread?,
        cfgFile: File
    ) = withContext(NonCancellable) {
        proc?.let { p ->
            runCatching { p.destroy() }
            val exited = runCatching { p.waitFor(300L, TimeUnit.MILLISECONDS) }.getOrDefault(false)
            if (!exited) {
                runCatching { p.destroyForcibly() }
                runCatching { p.waitFor(200L, TimeUnit.MILLISECONDS) }
            }
        }
        runCatching { drainThread?.interrupt() }
        runCatching { cfgFile.delete() }
    }

    private suspend fun closeHeadlessSingBox(
        server: CommandServer?,
        platform: HeadlessProbePlatformInterface?
    ) = withContext(NonCancellable) {
        SingBoxCoreBridge.withNativeLock {
            runCatching { server?.closeService() }
            runCatching { server?.close() }
        }
        runCatching { platform?.shutdown() }
    }

    private fun isLoopbackPortOpen(port: Int): Boolean =
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 120)
                true
            }
        }.getOrDefault(false)
}

/**
 * Lightweight, TUN-less `PlatformInterface` for ephemeral headless `libbox` service probes.
 * Requires no `VpnService`; relies on Hasuap's UID exclusion from any active TUN interface.
 */
private class HeadlessProbePlatformInterface(
    appContext: Context
) : PlatformInterface {

    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val dnsExecutor = Executors.newCachedThreadPool()
    private val underlyingNetwork = AtomicReference<Network?>(null)
    @Volatile
    private var defaultNetworkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile
    private var monitorClosed: Boolean = true
    @Volatile
    private var cachedCerts: List<String>? = null

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = false

    override fun autoDetectInterfaceControl(fd: Int) = Unit

    override fun openTun(options: TunOptions): Int {
        error("Headless probe does not support TUN inbound")
    }

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        closeDefaultInterfaceMonitor(listener)
        monitorClosed = false
        findBestPhysicalNetwork()?.let { publishUpdate(it, listener) }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (!monitorClosed) publishUpdate(network, listener)
            }
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (!monitorClosed) publishUpdate(network, listener, linkProperties)
            }
        }
        defaultNetworkCallback = cb
        runCatching { connectivityManager?.registerNetworkCallback(req, cb) }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
        monitorClosed = true
        val cb = defaultNetworkCallback
        defaultNetworkCallback = null
        if (cb != null) runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
    }

    override fun getInterfaces(): NetworkInterfaceIterator {
        val result = mutableListOf<LibboxNetworkInterface>()
        runCatching {
            val sysIfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (sysIfaces.hasMoreElements()) {
                val nif = sysIfaces.nextElement()
                val name = nif.name ?: continue
                if (!runCatching { nif.isUp }.getOrDefault(false)) continue
                val addresses = nif.interfaceAddresses?.mapNotNull { ia ->
                    val host = ia.address?.hostAddress?.substringBefore('%') ?: return@mapNotNull null
                    val prefix = ia.networkPrefixLength.toInt().let { p ->
                        if (p >= 0) p else if (ia.address is Inet6Address) 128 else 32
                    }
                    "$host/$prefix"
                }.orEmpty()
                if (addresses.isEmpty()) continue
                var flags = (1 shl 0) or (1 shl 5)
                if (runCatching { nif.isLoopback }.getOrDefault(false)) flags = flags or (1 shl 2)
                if (runCatching { nif.isPointToPoint }.getOrDefault(false)) flags = flags or (1 shl 3)
                result.add(
                    LibboxNetworkInterface().apply {
                        setName(name)
                        setIndex(nif.index)
                        setMTU(runCatching { nif.mtu }.getOrDefault(1500).coerceAtLeast(1280))
                        setType(3)
                        setFlags(flags)
                        setMetered(false)
                        setAddresses(SimpleStringIterator(addresses))
                        setDNSServer(SimpleStringIterator(emptyList()))
                    }
                )
            }
        }
        return SimpleInterfaceIterator(result)
    }

    override fun localDNSTransport(): LocalDNSTransport = object : LocalDNSTransport {
        override fun raw(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        override fun exchange(ctx: ExchangeContext, message: ByteArray) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || dnsExecutor.isShutdown) {
                runCatching { ctx.errnoCode(1) }
                return
            }
            val signal = CancellationSignal()
            runCatching { ctx.onCancel { signal.cancel() } }
            val net = underlyingNetwork.get() ?: findBestPhysicalNetwork()
            try {
                DnsResolver.getInstance().rawQuery(
                    net,
                    message,
                    DnsResolver.FLAG_EMPTY,
                    dnsExecutor,
                    signal,
                    object : DnsResolver.Callback<ByteArray> {
                        override fun onAnswer(answer: ByteArray, rcode: Int) {
                            runCatching { ctx.rawSuccess(answer) }
                        }
                        override fun onError(error: DnsResolver.DnsException) {
                            val errno = (error.cause as? ErrnoException)?.errno ?: 1
                            runCatching { ctx.errnoCode(errno) }
                        }
                    }
                )
            } catch (_: Throwable) {
                runCatching { ctx.errnoCode(1) }
            }
        }

        override fun lookup(ctx: ExchangeContext, network: String, domain: String) {
            if (dnsExecutor.isShutdown) {
                runCatching { ctx.errorCode(3) }
                return
            }
            runCatching {
                dnsExecutor.execute {
                    try {
                        val net = underlyingNetwork.get() ?: findBestPhysicalNetwork()
                        val all = if (net != null) net.getAllByName(domain) else InetAddress.getAllByName(domain)
                        val filtered = when (network.lowercase()) {
                            "ip4" -> all.filterIsInstance<Inet4Address>()
                            "ip6" -> all.filterIsInstance<Inet6Address>()
                            else -> all.toList()
                        }
                        val joined = filtered.mapNotNull { it.hostAddress }.joinToString("\n")
                        runCatching { ctx.success(joined) }
                    } catch (_: Throwable) {
                        runCatching { ctx.errorCode(3) }
                    }
                }
            }.onFailure {
                runCatching { ctx.errorCode(3) }
            }
        }
    }

    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int
    ): ConnectionOwner = ConnectionOwner()

    override fun underNetworkExtension(): Boolean = false
    override fun includeAllNetworks(): Boolean = false
    override fun useProcFS(): Boolean = false
    override fun clearDNSCache() = Unit
    override fun readWIFIState(): WIFIState? = null
    override fun sendNotification(notification: Notification) = Unit

    override fun systemCertificates(): StringIterator {
        val certs = cachedCerts ?: runCatching {
            val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
            val aliases = ks.aliases()
            buildList {
                while (aliases.hasMoreElements()) {
                    val cert = ks.getCertificate(aliases.nextElement()) as? X509Certificate ?: continue
                    val b64 = Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
                    add("-----BEGIN CERTIFICATE-----\n$b64\n-----END CERTIFICATE-----")
                }
            }
        }.getOrDefault(emptyList()).also { cachedCerts = it }
        return SimpleStringIterator(certs)
    }

    fun shutdown() {
        closeDefaultInterfaceMonitor(null)
        runCatching { dnsExecutor.shutdownNow() }
    }

    private fun findBestPhysicalNetwork(): Network? {
        val cm = connectivityManager ?: return null
        return runCatching {
            val active = cm.activeNetwork
            if (active != null) {
                val caps = cm.getNetworkCapabilities(active)
                if (caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                ) return@runCatching active
            }
            @Suppress("DEPRECATION")
            cm.allNetworks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }
        }.getOrNull()
    }

    private fun publishUpdate(
        network: Network,
        listener: InterfaceUpdateListener,
        lp: LinkProperties? = null
    ) {
        if (monitorClosed) return
        val cm = connectivityManager ?: return
        runCatching {
            if (monitorClosed) return
            val caps = cm.getNetworkCapabilities(network)
            if (caps != null && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return
            val props = lp ?: cm.getLinkProperties(network) ?: return
            val name = props.interfaceName?.takeIf { it.isNotBlank() } ?: return
            val idx = runCatching { NetworkInterface.getByName(name)?.index ?: -1 }.getOrDefault(-1)
            val metered = caps?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) } ?: false
            underlyingNetwork.set(network)
            if (!monitorClosed) {
                listener.updateDefaultInterface(name, idx, metered, false)
            }
        }
    }

    private class SimpleStringIterator(private val items: List<String>) : StringIterator {
        private var i = 0
        override fun hasNext(): Boolean = i < items.size
        override fun len(): Int = items.size
        override fun next(): String = if (i < items.size) items[i++] else ""
    }

    private class SimpleInterfaceIterator(private val items: List<LibboxNetworkInterface>) :
        NetworkInterfaceIterator {
        private var i = 0
        override fun hasNext(): Boolean = i < items.size
        override fun next(): LibboxNetworkInterface =
            if (i < items.size) items[i++] else LibboxNetworkInterface()
    }
}
