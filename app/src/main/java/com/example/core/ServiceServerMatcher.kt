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
import com.example.model.ProxySpeedResult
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
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface
import kotlin.math.roundToInt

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

    private const val MAX_SPEED_PROBE_NODES = 12
    private const val SPEEDTEST_MAX_BYTES = 2L * 1024L * 1024L
    private const val SPEEDTEST_MIN_VALID_BYTES = 32L * 1024L
    private const val SPEEDTEST_MAX_DURATION_NS = 3_500_000_000L
    private const val SPEEDTEST_CONNECT_TIMEOUT_MS = 4000
    private const val SPEEDTEST_READ_TIMEOUT_MS = 4000
    private val SPEEDTEST_URLS = listOf(
        "https://speed.cloudflare.com/__down?bytes=2097152",
        "https://ash-speed.hetzner.com/100MB.bin"
    )
    private val speedCancelDisconnectExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "hasuap-speed-cancel").apply { isDaemon = true }
    }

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
     * Builds a Hiddify-compatible URLTest HTTP probe target from [TunnelSettings.urlTestEndpoint].
     */
    fun buildUrlTestTarget(rawEndpoint: String): ServiceTarget {
        val cleaned = rawEndpoint.trim()
            .takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            ?: "https://www.gstatic.com/generate_204"
        val host = runCatching { java.net.URL(cleaned).host.lowercase() }.getOrDefault("www.gstatic.com")
        return ServiceTarget(
            id = "hiddify_urltest",
            name = "URLTest",
            host = host,
            url = cleaned,
            category = ServiceCategory.CUSTOM,
            isPrimary = false,
            rule = ProbeRule.STANDARD,
            fallbackUrls = emptyList()
        )
    }

    /**
     * Hiddify-style real end-to-end proxy URLTest probe across [profiles].
     *
     * Stage 1: For TCP-based protocols (VLESS/VMess/Trojan/SS), quickly fails completely unreachable
     * TCP endpoints (`PING_TIMEOUT` in ~1.8s) so dead hosts don't stall headless batches.
     * UDP protocols (Hysteria2, WireGuard, WARP) skip Stage 1 and test directly via sing-box.
     * Stage 2: Tests actual HTTP `generate_204` end-to-end reachability and RTT through each proxy
     * outbound using isolated Xray-core / headless sing-box batches.
     */
    suspend fun probeUrlTest(
        context: Context,
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        onNodeMeasured: (profileId: String, pingMs: Int) -> Unit = { _, _ -> }
    ): Map<String, Int> = withContext(Dispatchers.IO) {
        if (profiles.isEmpty()) return@withContext emptyMap()
        val distinctProfiles = profiles.distinctBy { it.id }
        val results = java.util.Collections.synchronizedMap(LinkedHashMap<String, Int>())
        val target = buildUrlTestTarget(settings.urlTestEndpoint)

        val invalid = mutableListOf<VpnProfile>()
        val udpNodes = mutableListOf<VpnProfile>()
        val tcpNodes = mutableListOf<VpnProfile>()

        distinctProfiles.forEach { p ->
            if (p.id.isBlank() || p.address.isBlank() || p.port !in 1..65535) {
                invalid.add(p)
            } else if (p.protocolEnum == ProtocolType.HYSTERIA2 ||
                p.protocolEnum == ProtocolType.WIREGUARD ||
                p.protocolEnum == ProtocolType.WARP
            ) {
                udpNodes.add(p)
            } else {
                tcpNodes.add(p)
            }
        }

        invalid.forEach { p ->
            if (p.id.isNotBlank()) {
                results[p.id] = LatencyProber.PING_TIMEOUT
                onNodeMeasured(p.id, LatencyProber.PING_TIMEOUT)
            }
        }

        // Stage 1: Fast TCP reachability gate for TCP protocols
        val tcpGate = Semaphore(12)
        val tcpReachable = coroutineScope {
            tcpNodes.map { p ->
                async(Dispatchers.IO) {
                    tcpGate.withPermit {
                        currentCoroutineContext().ensureActive()
                        val tcpMs = LatencyProber.measureTcpEndpoint(p.address, p.port, timeoutMs = 1800)
                        if (tcpMs <= 0) {
                            results[p.id] = LatencyProber.PING_TIMEOUT
                            HiddifyNodeHealthTracker.recordFailure(p.id, isDrop = false)
                            onNodeMeasured(p.id, LatencyProber.PING_TIMEOUT)
                            null
                        } else {
                            p
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }

        val probePool = orderCandidates(tcpReachable + udpNodes, activeProfileId = null)
        if (probePool.isEmpty()) {
            LiveLogBuffer.i("UrlTest", "Hiddify URLTest: 0/${distinctProfiles.size} TCP-reachable")
            return@withContext results.toMap()
        }

        val xrayAvailable = XrayCoreBridge.isAvailable(context)
        val xrayNodes = mutableListOf<VpnProfile>()
        val singBoxNodes = mutableListOf<VpnProfile>()
        probePool.forEach { p ->
            if (xrayAvailable && XrayConfigCompiler.isXraySupportedProtocol(p)) {
                xrayNodes.add(p)
            } else {
                singBoxNodes.add(p)
            }
        }

        LiveLogBuffer.i(
            "UrlTest",
            "Hiddify proxy URLTest (${target.url}) for ${probePool.size}/${distinctProfiles.size} node(s) [xray=${xrayNodes.size}, sing-box=${singBoxNodes.size}]"
        )

        val handleResult: (ServerServiceMatchResult) -> Unit = { item ->
            if (item.status != ServerMatchStatus.CHECKING && item.status != ServerMatchStatus.PENDING) {
                val pingMs = if (item.status == ServerMatchStatus.AVAILABLE && item.latencyMs > 0) {
                    item.latencyMs.coerceIn(1, 60000)
                } else {
                    LatencyProber.PING_TIMEOUT
                }
                results[item.profile.id] = pingMs
                if (pingMs > 0) {
                    HiddifyNodeHealthTracker.recordSuccess(item.profile.id, viaProxyUrlTest = true)
                } else {
                    HiddifyNodeHealthTracker.recordFailure(item.profile.id, isDrop = false)
                }
                onNodeMeasured(item.profile.id, pingMs)
            }
        }

        for (chunk in xrayNodes.chunked(XRAY_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runXrayBatchWithFallback(context, target, chunk, settings, handleResult)
        }
        for (chunk in singBoxNodes.chunked(SINGBOX_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runSingBoxBatchWithFallback(context, target, chunk, settings, handleResult)
        }

        val okCount = results.values.count { it > 0 }
        LiveLogBuffer.i("UrlTest", "Hiddify proxy URLTest done: $okCount/${distinctProfiles.size} working")
        results.toMap()
    }

    /**
     * Real internet download speed probe through each proxy server (used by [AutoSelectStrategy.MAX_SPEED]).
     *
     * Stage 1: Fast TCP reachability filter on TCP nodes.
     * Stage 2 (if pool > [MAX_SPEED_PROBE_NODES]): Fast HTTP URLTest across all reachable nodes so every
     * node gets an updated latency, then selects the top [MAX_SPEED_PROBE_NODES] priority/lowest-ping candidates.
     * Stage 3: Measures uncontested sequential (concurrency = 1) internet download throughput (up to 2 MiB
     * or 3.5s per server) through isolated Xray-core / headless sing-box proxy ports.
     */
    suspend fun probeSpeedTest(
        context: Context,
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        onNodeMeasured: (profileId: String, result: ProxySpeedResult) -> Unit = { _, _ -> }
    ): Map<String, ProxySpeedResult> = withContext(Dispatchers.IO) {
        if (profiles.isEmpty()) return@withContext emptyMap()
        val distinctProfiles = profiles.distinctBy { it.id }
        val results = java.util.Collections.synchronizedMap(LinkedHashMap<String, ProxySpeedResult>())

        val invalid = mutableListOf<VpnProfile>()
        val udpNodes = mutableListOf<VpnProfile>()
        val tcpNodes = mutableListOf<VpnProfile>()

        distinctProfiles.forEach { p ->
            if (p.id.isBlank() || p.address.isBlank() || p.port !in 1..65535) {
                invalid.add(p)
            } else if (p.protocolEnum == ProtocolType.HYSTERIA2 ||
                p.protocolEnum == ProtocolType.WIREGUARD ||
                p.protocolEnum == ProtocolType.WARP
            ) {
                udpNodes.add(p)
            } else {
                tcpNodes.add(p)
            }
        }

        invalid.forEach { p ->
            if (p.id.isNotBlank()) {
                val res = ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
                results[p.id] = res
                onNodeMeasured(p.id, res)
            }
        }

        // Stage 1: Fast TCP reachability gate
        val tcpGate = Semaphore(12)
        val tcpReachable = coroutineScope {
            tcpNodes.map { p ->
                async(Dispatchers.IO) {
                    tcpGate.withPermit {
                        currentCoroutineContext().ensureActive()
                        val tcpMs = LatencyProber.measureTcpEndpoint(p.address, p.port, timeoutMs = 1800)
                        if (tcpMs <= 0) {
                            val res = ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
                            results[p.id] = res
                            HiddifyNodeHealthTracker.recordSpeed(p.id, res.pingMs, res.speedKbps)
                            onNodeMeasured(p.id, res)
                            null
                        } else {
                            p to tcpMs
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }

        val tcpMsById = tcpReachable.associate { it.first.id to it.second }
        val initialReachable = LatencyProber.prioritizeAutoCandidates(
            orderCandidates(tcpReachable.map { it.first } + udpNodes, activeProfileId = null),
            settings.autoSelectConfig
        )
        if (initialReachable.isEmpty()) {
            LiveLogBuffer.i("SpeedTest", "Internet SpeedTest: 0/${distinctProfiles.size} TCP-reachable")
            return@withContext results.toMap()
        }

        val xrayAvailable = XrayCoreBridge.isAvailable(context)
        val pingById = java.util.Collections.synchronizedMap(LinkedHashMap<String, Int>())
        tcpMsById.forEach { (id, ms) -> pingById[id] = ms }

        // Stage 2: If there are more reachable servers than MAX_SPEED_PROBE_NODES, run fast HTTP URLTest
        // first so all servers get live latency and we download-test the top 12 working candidates.
        val speedPool: List<VpnProfile> = if (initialReachable.size > MAX_SPEED_PROBE_NODES) {
            val target = buildUrlTestTarget(settings.urlTestEndpoint)
            val xrayAll = mutableListOf<VpnProfile>()
            val singBoxAll = mutableListOf<VpnProfile>()
            initialReachable.forEach { p ->
                if (xrayAvailable && XrayConfigCompiler.isXraySupportedProtocol(p)) xrayAll.add(p)
                else singBoxAll.add(p)
            }
            val urlTestHandler: (ServerServiceMatchResult) -> Unit = { item ->
                if (item.status != ServerMatchStatus.CHECKING && item.status != ServerMatchStatus.PENDING) {
                    val pingMs = if (item.status == ServerMatchStatus.AVAILABLE && item.latencyMs > 0) {
                        item.latencyMs.coerceIn(1, 60000)
                    } else {
                        LatencyProber.PING_TIMEOUT
                    }
                    pingById[item.profile.id] = pingMs
                    if (pingMs <= 0) {
                        val failRes = ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
                        results[item.profile.id] = failRes
                        HiddifyNodeHealthTracker.recordSpeed(item.profile.id, failRes.pingMs, failRes.speedKbps)
                        onNodeMeasured(item.profile.id, failRes)
                    } else {
                        val partial = ProxySpeedResult(pingMs, LatencyProber.SPEED_UNTESTED)
                        results[item.profile.id] = partial
                        HiddifyNodeHealthTracker.recordSuccess(item.profile.id, viaProxyUrlTest = true)
                        onNodeMeasured(item.profile.id, partial)
                    }
                }
            }
            for (chunk in xrayAll.chunked(XRAY_BATCH_SIZE)) {
                currentCoroutineContext().ensureActive()
                runXrayBatchWithFallback(context, target, chunk, settings, urlTestHandler)
            }
            for (chunk in singBoxAll.chunked(SINGBOX_BATCH_SIZE)) {
                currentCoroutineContext().ensureActive()
                runSingBoxBatchWithFallback(context, target, chunk, settings, urlTestHandler)
            }
            val working = initialReachable.filter { (pingById[it.id] ?: -1) > 0 }
            val prioritized = LatencyProber.prioritizeAutoCandidates(
                working.sortedBy { pingById[it.id] ?: 99999 },
                settings.autoSelectConfig
            )
            prioritized.take(MAX_SPEED_PROBE_NODES)
        } else {
            initialReachable
        }

        if (speedPool.isEmpty()) {
            LiveLogBuffer.i("SpeedTest", "Internet SpeedTest: 0/${distinctProfiles.size} reachable")
            return@withContext results.toMap()
        }

        val xraySpeedNodes = mutableListOf<VpnProfile>()
        val singBoxSpeedNodes = mutableListOf<VpnProfile>()
        speedPool.forEach { p ->
            if (xrayAvailable && XrayConfigCompiler.isXraySupportedProtocol(p)) {
                xraySpeedNodes.add(p)
            } else {
                singBoxSpeedNodes.add(p)
            }
        }

        LiveLogBuffer.i(
            "SpeedTest",
            "Testing real internet download speed for ${speedPool.size}/${distinctProfiles.size} node(s) [xray=${xraySpeedNodes.size}, sing-box=${singBoxSpeedNodes.size}]"
        )

        val probeSequentialPorts: suspend (List<VpnProfile>, Map<String, Int>, String) -> Unit = { batch, portById, engine ->
            for (p in batch) {
                currentCoroutineContext().ensureActive()
                val port = portById[p.id]
                val measured = if (port != null && port in 1..65535) {
                    measureProxyDownloadSpeed(
                        proxyPort = port,
                        fallbackPingMs = pingById[p.id] ?: LatencyProber.PING_UNTESTED
                    )
                } else {
                    ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
                }
                results[p.id] = measured
                HiddifyNodeHealthTracker.recordSpeed(p.id, measured.pingMs, measured.speedKbps)
                onNodeMeasured(p.id, measured)
                if (measured.speedKbps > 0) {
                    val mbps = measured.speedKbps / 1000.0
                    LiveLogBuffer.d(
                        "SpeedTest",
                        "${p.name} [$engine]: ${String.format(java.util.Locale.US, "%.1f", mbps)} Mbps (${measured.pingMs} ms)"
                    )
                } else {
                    LiveLogBuffer.d("SpeedTest", "${p.name} [$engine]: speed test failed (ping=${measured.pingMs})")
                }
            }
        }

        for (chunk in xraySpeedNodes.chunked(XRAY_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runXrayCustomBatchWithFallback(
                context = context,
                batch = chunk,
                settings = settings,
                onNodeStartupFailed = { failed ->
                    val res = ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
                    results[failed.id] = res
                    HiddifyNodeHealthTracker.recordSpeed(failed.id, res.pingMs, res.speedKbps)
                    onNodeMeasured(failed.id, res)
                },
                probeBatch = { active, ports -> probeSequentialPorts(active, ports, "xray") }
            )
        }

        for (chunk in singBoxSpeedNodes.chunked(SINGBOX_BATCH_SIZE)) {
            currentCoroutineContext().ensureActive()
            runSingBoxCustomBatchWithFallback(
                context = context,
                batch = chunk,
                settings = settings,
                onNodeStartupFailed = { failed ->
                    val res = ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
                    results[failed.id] = res
                    HiddifyNodeHealthTracker.recordSpeed(failed.id, res.pingMs, res.speedKbps)
                    onNodeMeasured(failed.id, res)
                },
                probeBatch = { active, ports -> probeSequentialPorts(active, ports, "sing-box") }
            )
        }

        val okSpeeds = results.values.count { it.speedKbps > 0 }
        val peakKbps = results.values.maxOfOrNull { it.speedKbps }?.takeIf { it > 0 } ?: 0
        LiveLogBuffer.i(
            "SpeedTest",
            "Internet SpeedTest complete: $okSpeeds/${speedPool.size} measured, peak ${String.format(java.util.Locale.US, "%.1f", peakKbps / 1000.0)} Mbps"
        )
        results.toMap()
    }

    private suspend fun measureProxyDownloadSpeed(
        proxyPort: Int,
        fallbackPingMs: Int = LatencyProber.PING_UNTESTED
    ): ProxySpeedResult = withContext(Dispatchers.IO) {
        val activeConn = AtomicReference<HttpURLConnection?>(null)
        val cancelHandle: DisposableHandle? = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                val c = activeConn.getAndSet(null)
                if (c != null) {
                    runCatching { speedCancelDisconnectExecutor.execute { runCatching { c.disconnect() } } }
                }
            }
        }
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
        var bestObservedPing = fallbackPingMs
        try {
            for (urlStr in SPEEDTEST_URLS) {
                currentCoroutineContext().ensureActive()
                var conn: HttpURLConnection? = null
                try {
                    val url = URL(urlStr)
                    val startNs = System.nanoTime()
                    conn = (url.openConnection(proxy) as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = SPEEDTEST_CONNECT_TIMEOUT_MS
                        readTimeout = SPEEDTEST_READ_TIMEOUT_MS
                        instanceFollowRedirects = false
                        useCaches = false
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Android 14; Mobile) Hasuap/1.0")
                        setRequestProperty("Accept", "*/*")
                        setRequestProperty("Accept-Encoding", "identity")
                        setRequestProperty("Cache-Control", "no-store")
                        setRequestProperty("Connection", "close")
                        if (urlStr.endsWith(".bin")) {
                            setRequestProperty("Range", "bytes=0-${SPEEDTEST_MAX_BYTES - 1L}")
                        }
                    }
                    activeConn.set(conn)

                    val code = conn.responseCode
                    val ttfbNs = System.nanoTime()
                    val ttfbMs = TimeUnit.NANOSECONDS.toMillis(ttfbNs - startNs).toInt().coerceIn(1, 60000)
                    if (code in 200..299) {
                        if (bestObservedPing <= 0) bestObservedPing = ttfbMs
                        val buf = ByteArray(32 * 1024)
                        var totalBytes = 0L
                        val transferStartNs = System.nanoTime()
                        conn.inputStream.use { input ->
                            while (currentCoroutineContext().isActive) {
                                val elapsedNs = System.nanoTime() - transferStartNs
                                if (totalBytes >= SPEEDTEST_MAX_BYTES || elapsedNs >= SPEEDTEST_MAX_DURATION_NS) {
                                    break
                                }
                                val toRead = minOf(buf.size.toLong(), SPEEDTEST_MAX_BYTES - totalBytes).toInt()
                                val n = input.read(buf, 0, toRead)
                                if (n < 0) break
                                totalBytes += n
                            }
                        }
                        val transferElapsedNs = (System.nanoTime() - transferStartNs).coerceAtLeast(20_000_000L)
                        if (totalBytes >= SPEEDTEST_MIN_VALID_BYTES) {
                            val elapsedSec = transferElapsedNs.toDouble() / 1_000_000_000.0
                            val kbps = ((totalBytes.toDouble() * 8.0) / elapsedSec / 1000.0)
                                .roundToInt()
                                .coerceIn(1, 5_000_000)
                            val pingOut = if (bestObservedPing > 0) bestObservedPing else ttfbMs
                            return@withContext ProxySpeedResult(pingMs = pingOut, speedKbps = kbps)
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Try fallback speed endpoint
                } finally {
                    activeConn.compareAndSet(conn, null)
                    runCatching { conn?.disconnect() }
                }
            }
            val finalPing = if (bestObservedPing > 0) bestObservedPing else LatencyProber.PING_TIMEOUT
            ProxySpeedResult(pingMs = finalPing, speedKbps = LatencyProber.SPEED_TIMEOUT)
        } finally {
            cancelHandle?.dispose()
            activeConn.getAndSet(null)?.let { c -> runCatching { c.disconnect() } }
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
        runXrayCustomBatchWithFallback(
            context = context,
            batch = batch,
            settings = settings,
            onNodeStartupFailed = { single ->
                onUpdate(
                    ServerServiceMatchResult(
                        profile = single,
                        status = ServerMatchStatus.BLOCKED,
                        failReason = ServiceFailReason.CONN_RESET,
                        engineTag = "xray"
                    )
                )
            },
            probeBatch = { activeBatch, ports ->
                probeBatchPorts(
                    target = target,
                    batch = activeBatch,
                    portByProfileId = ports,
                    concurrency = XRAY_CONCURRENCY,
                    engineTag = "xray",
                    onUpdate = onUpdate
                )
            }
        )
    }

    private suspend fun runXrayCustomBatchWithFallback(
        context: Context,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        onNodeStartupFailed: (VpnProfile) -> Unit,
        probeBatch: suspend (activeBatch: List<VpnProfile>, portByProfileId: Map<String, Int>) -> Unit
    ) {
        currentCoroutineContext().ensureActive()
        val started = runXrayCustomBatch(context, batch, settings, probeBatch)
        if (!started) {
            if (batch.size > 1) {
                val mid = batch.size / 2
                LiveLogBuffer.w("ServiceMatch", "Xray probe batch (${batch.size}) failed startup; bisecting")
                runXrayCustomBatchWithFallback(context, batch.subList(0, mid), settings, onNodeStartupFailed, probeBatch)
                runXrayCustomBatchWithFallback(context, batch.subList(mid, batch.size), settings, onNodeStartupFailed, probeBatch)
            } else {
                onNodeStartupFailed(batch.first())
            }
        }
    }

    private suspend fun runXrayCustomBatch(
        context: Context,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        probeBatch: suspend (activeBatch: List<VpnProfile>, portByProfileId: Map<String, Int>) -> Unit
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

            probeBatch(batch, compiled.portByProfileId)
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
        runSingBoxCustomBatchWithFallback(
            context = context,
            batch = batch,
            settings = settings,
            onNodeStartupFailed = { single ->
                onUpdate(
                    ServerServiceMatchResult(
                        profile = single,
                        status = ServerMatchStatus.BLOCKED,
                        failReason = ServiceFailReason.CONN_RESET,
                        engineTag = "sing-box"
                    )
                )
            },
            probeBatch = { activeNodes, ports ->
                probeBatchPorts(
                    target = target,
                    batch = activeNodes,
                    portByProfileId = ports,
                    concurrency = SINGBOX_CONCURRENCY,
                    engineTag = "sing-box",
                    onUpdate = onUpdate
                )
            }
        )
    }

    private suspend fun runSingBoxCustomBatchWithFallback(
        context: Context,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        onNodeStartupFailed: (VpnProfile) -> Unit,
        probeBatch: suspend (activeNodes: List<VpnProfile>, portByProfileId: Map<String, Int>) -> Unit
    ) {
        currentCoroutineContext().ensureActive()
        val started = runSingBoxCustomBatch(context, batch, settings, onNodeStartupFailed, probeBatch)
        if (!started) {
            if (batch.size > 1) {
                val mid = batch.size / 2
                LiveLogBuffer.w("ServiceMatch", "sing-box probe batch (${batch.size}) failed startup; bisecting")
                runSingBoxCustomBatchWithFallback(context, batch.subList(0, mid), settings, onNodeStartupFailed, probeBatch)
                runSingBoxCustomBatchWithFallback(context, batch.subList(mid, batch.size), settings, onNodeStartupFailed, probeBatch)
            } else {
                onNodeStartupFailed(batch.first())
            }
        }
    }

    private suspend fun runSingBoxCustomBatch(
        context: Context,
        batch: List<VpnProfile>,
        settings: TunnelSettings,
        onNodeStartupFailed: (VpnProfile) -> Unit,
        probeBatch: suspend (activeNodes: List<VpnProfile>, portByProfileId: Map<String, Int>) -> Unit
    ): Boolean {
        val compiled = SingBoxConfigCompiler.compileProbeBatch(
            profiles = batch,
            tlsConfig = settings.tlsConfig,
            dnsRemote = settings.dnsRemote
        ) ?: return false

        // Mark any skipped invalid nodes immediately
        if (compiled.skippedIds.isNotEmpty()) {
            val skippedSet = compiled.skippedIds.toSet()
            batch.filter { it.id in skippedSet }.forEach(onNodeStartupFailed)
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

            probeBatch(activeNodes, compiled.portByProfileId)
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
