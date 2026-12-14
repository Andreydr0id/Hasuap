package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.model.AutoSelectConfig
import com.example.model.AutoSelectStrategy
import com.example.model.ProxySpeedResult
import com.example.model.SecurityMode
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.coroutines.resume

object LatencyProber {
    const val PING_UNTESTED = -1
    const val PING_TIMEOUT = -2
    const val SPEED_UNTESTED = -1
    const val SPEED_TIMEOUT = -2
    private const val TIMEOUT_MS = 3500
    private const val DNS_TIMEOUT_MS = 2000L
    private const val HARD_PROBE_TIMEOUT_MS = 5500L
    private val IPV4_LITERAL = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")
    private val probeThreadCounter = AtomicInteger(1)
    private val probeExecutor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "hasuap-probe-${probeThreadCounter.getAndIncrement()}").apply {
            isDaemon = true
        }
    }

    @Volatile
    private var appContext: Context? = null

    /**
     * Registers the application context so latency probes explicitly resolve DNS and bind TCP
     * sockets to the underlying non-VPN physical [Network] (Wi-Fi / Cellular), guaranteeing
     * direct measurements even while a VPN tunnel or system proxy is active.
     */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Direct TCP connect (and TLS handshake check for plain TLS nodes) latency measurement,
     * always bypassing any active VPN tunnel, FakeIP DNS, and system/local proxy.
     * Protected by strict coroutine & socket deadlines so it can never hang indefinitely.
     * Returns RTT in milliseconds (1..60000) or [PING_TIMEOUT] (-2) when unreachable.
     */
    suspend fun measureProfile(profile: VpnProfile): Int {
        val host = profile.address.trim()
        val port = profile.port.coerceIn(1, 65535)
        if (host.isBlank()) {
            HiddifyNodeHealthTracker.recordFailure(profile.id, isDrop = false)
            return PING_TIMEOUT
        }

        val physicalNet = findPhysicalNetwork()
        val address = resolveDirectWithTimeout(host, physicalNet) ?: run {
            HiddifyNodeHealthTracker.recordFailure(profile.id, isDrop = false)
            return PING_TIMEOUT
        }

        val measured = withTimeoutOrNull(HARD_PROBE_TIMEOUT_MS) {
            runSocketProbe { socketRef, sslRef ->
                try {
                    val socket = Socket(Proxy.NO_PROXY)
                    socketRef.set(socket)
                    socket.tcpNoDelay = true
                    socket.soTimeout = TIMEOUT_MS
                    if (physicalNet != null) {
                        runCatching { physicalNet.bindSocket(socket) }
                    }
                    val startNs = System.nanoTime()
                    socket.connect(InetSocketAddress(address, port), TIMEOUT_MS)
                    val tcpMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                        .toInt().coerceIn(1, 60000)

                    // For plain TLS (non-Reality) measure handshake over the same bound direct socket
                    if (profile.securityEnum == SecurityMode.TLS && tcpMs < 1500) {
                        val sni = profile.sni.ifBlank { host }
                        runCatching {
                            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                            val ssl = sslFactory.createSocket(socket, sni, port, true) as SSLSocket
                            sslRef.set(ssl)
                            ssl.soTimeout = TIMEOUT_MS
                            ssl.startHandshake()
                            val tlsMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                                .toInt().coerceIn(1, 60000)
                            return@runSocketProbe tlsMs
                        }
                    }
                    tcpMs
                } catch (_: Exception) {
                    PING_TIMEOUT
                } finally {
                    runCatching { sslRef.getAndSet(null)?.close() }
                    runCatching { socketRef.getAndSet(null)?.close() }
                }
            }
        } ?: PING_TIMEOUT

        if (measured > 0) {
            HiddifyNodeHealthTracker.recordSuccess(profile.id, viaProxyUrlTest = false)
        } else {
            HiddifyNodeHealthTracker.recordFailure(profile.id, isDrop = false)
        }
        return measured
    }

    /**
     * Direct TCP connect latency test to [host]:[port], bypassing any active VPN tunnel or proxy.
     */
    suspend fun measureTcpEndpoint(host: String, port: Int, timeoutMs: Int = 2000): Int {
        val trimmed = host.trim()
        if (trimmed.isEmpty() || port !in 1..65535) return PING_TIMEOUT

        val physicalNet = findPhysicalNetwork()
        val address = resolveDirectWithTimeout(trimmed, physicalNet) ?: return PING_TIMEOUT

        return withTimeoutOrNull(timeoutMs.coerceIn(500, 10000) + 1500L) {
            runSocketProbe { socketRef, _ ->
                try {
                    val socket = Socket(Proxy.NO_PROXY)
                    socketRef.set(socket)
                    socket.tcpNoDelay = true
                    socket.soTimeout = timeoutMs
                    if (physicalNet != null) {
                        runCatching { physicalNet.bindSocket(socket) }
                    }
                    val startNs = System.nanoTime()
                    socket.connect(InetSocketAddress(address, port), timeoutMs)
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                        .toInt().coerceIn(1, 60000)
                } catch (_: Exception) {
                    PING_TIMEOUT
                } finally {
                    runCatching { socketRef.getAndSet(null)?.close() }
                }
            }
        } ?: PING_TIMEOUT
    }

    private suspend fun runSocketProbe(
        block: (socketRef: AtomicReference<Socket?>, sslRef: AtomicReference<SSLSocket?>) -> Int
    ): Int = suspendCancellableCoroutine { cont ->
        val socketRef = AtomicReference<Socket?>(null)
        val sslRef = AtomicReference<SSLSocket?>(null)
        val future = probeExecutor.submit {
            val res = runCatching { block(socketRef, sslRef) }.getOrDefault(PING_TIMEOUT)
            if (cont.isActive) {
                cont.resume(res)
            }
        }
        cont.invokeOnCancellation {
            runCatching { sslRef.getAndSet(null)?.close() }
            runCatching { socketRef.getAndSet(null)?.close() }
            future.cancel(true)
        }
    }

    private suspend fun resolveDirectWithTimeout(host: String, physicalNet: Network?): InetAddress? {
        val clean = host.trim('[', ']')
        if (clean.isEmpty()) return null
        if (IPV4_LITERAL.matches(clean) || clean.contains(':')) {
            return runCatching { InetAddress.getByName(clean) }.getOrNull()
        }
        return withTimeoutOrNull(DNS_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val future = probeExecutor.submit {
                    val resolved = runCatching {
                        val candidates = if (physicalNet != null) {
                            runCatching { physicalNet.getAllByName(clean) }.getOrNull()
                        } else {
                            null
                        } ?: InetAddress.getAllByName(clean)
                        val real = candidates.filterNot { isFakeIp(it) }
                        val pool = if (real.isNotEmpty()) real else {
                            if (physicalNet == null) emptyList() else candidates.toList()
                        }
                        pool.firstOrNull { it is Inet4Address } ?: pool.firstOrNull()
                    }.getOrNull()
                    if (cont.isActive) {
                        cont.resume(resolved)
                    }
                }
                cont.invokeOnCancellation { future.cancel(true) }
            }
        }
    }

    private fun isFakeIp(addr: InetAddress): Boolean {
        val bytes = addr.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            return b0 == 198 && (b1 == 18 || b1 == 19)
        }
        return false
    }

    private fun findPhysicalNetwork(): Network? {
        val ctx = appContext ?: return null
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        return runCatching {
            val active = cm.activeNetwork
            if (active != null) {
                val caps = cm.getNetworkCapabilities(active)
                if (caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                ) {
                    return@runCatching active
                }
            }
            @Suppress("DEPRECATION")
            cm.allNetworks
                .mapNotNull { net ->
                    val caps = cm.getNetworkCapabilities(net) ?: return@mapNotNull null
                    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    ) {
                        return@mapNotNull null
                    }
                    var score = 0
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) score += 100
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)) score += 50
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) score += 20
                    else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) score += 15
                    else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) score += 10
                    net to score
                }
                .maxByOrNull { it.second }
                ?.first
        }.getOrNull()
    }

    /**
     * Extracts the host portion of a `host:port` or `[ipv6]:port` endpoint string.
     */
    fun extractHostFromEndpoint(endpoint: String): String {
        val trimmed = endpoint.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("[")) {
            val end = trimmed.indexOf(']')
            if (end > 1) return trimmed.substring(1, end)
        }
        val colon = trimmed.lastIndexOf(':')
        return if (colon > 0 && trimmed.indexOf(':') == colon) {
            trimmed.substring(0, colon)
        } else {
            trimmed
        }
    }

    /**
     * Hiddify-style probe: uses real end-to-end HTTP `generate_204` proxy URLTest when
     * `settings.autoSelectConfig.realProxyUrlTest` is true and Android [Context] is available,
     * falling back cleanly to direct TCP/TLS probing when disabled or offline/unavailable.
     */
    suspend fun measureAllHiddify(
        context: Context?,
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        onNodeMeasured: (profileId: String, pingMs: Int) -> Unit = { _, _ -> }
    ): Map<String, Int> {
        if (profiles.isEmpty()) return emptyMap()
        if (context != null && settings.autoSelectConfig.realProxyUrlTest) {
            val proxyResults = runCatching {
                ServiceServerMatcher.probeUrlTest(
                    context = context,
                    profiles = profiles,
                    settings = settings,
                    onNodeMeasured = onNodeMeasured
                )
            }.getOrNull()
            if (!proxyResults.isNullOrEmpty()) {
                return proxyResults
            }
        }
        return measureAll(profiles = profiles, onNodeMeasured = onNodeMeasured)
    }

    suspend fun measureSingleHiddify(
        context: Context?,
        profile: VpnProfile,
        settings: TunnelSettings
    ): Int {
        if (context != null && settings.autoSelectConfig.realProxyUrlTest) {
            val res = runCatching {
                ServiceServerMatcher.probeUrlTest(
                    context = context,
                    profiles = listOf(profile),
                    settings = settings
                )[profile.id]
            }.getOrNull()
            if (res != null) return res
        }
        return measureProfile(profile)
    }

    /**
     * Real internet download speed probe through each proxy server (returns both HTTP TTFB `pingMs`
     * and measured throughput `speedKbps`). Falls back to [measureAllHiddify] latency probing when
     * Android [Context] or proxy URLTest is unavailable.
     */
    suspend fun measureAllSpeeds(
        context: Context?,
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        onNodeMeasured: (profileId: String, result: ProxySpeedResult) -> Unit = { _, _ -> }
    ): Map<String, ProxySpeedResult> {
        if (profiles.isEmpty()) return emptyMap()
        if (context != null && settings.autoSelectConfig.realProxyUrlTest) {
            val speedResults = runCatching {
                ServiceServerMatcher.probeSpeedTest(
                    context = context,
                    profiles = profiles,
                    settings = settings,
                    onNodeMeasured = onNodeMeasured
                )
            }.getOrNull()
            if (!speedResults.isNullOrEmpty()) {
                return speedResults
            }
        }
        val latencyResults = measureAll(profiles = profiles) { id, ping ->
            onNodeMeasured(id, ProxySpeedResult(pingMs = ping, speedKbps = SPEED_UNTESTED))
        }
        return latencyResults.mapValues { (_, ping) ->
            ProxySpeedResult(pingMs = ping, speedKbps = SPEED_UNTESTED)
        }
    }

    suspend fun measureSingleSpeed(
        context: Context?,
        profile: VpnProfile,
        settings: TunnelSettings
    ): ProxySpeedResult {
        if (context != null && settings.autoSelectConfig.realProxyUrlTest) {
            val res = runCatching {
                ServiceServerMatcher.probeSpeedTest(
                    context = context,
                    profiles = listOf(profile),
                    settings = settings
                )[profile.id]
            }.getOrNull()
            if (res != null) return res
        }
        val ping = measureProfile(profile)
        return ProxySpeedResult(pingMs = ping, speedKbps = SPEED_UNTESTED)
    }

    suspend fun measureAll(
        profiles: List<VpnProfile>,
        concurrency: Int = 8,
        onNodeMeasured: (profileId: String, pingMs: Int) -> Unit = { _, _ -> }
    ): Map<String, Int> = coroutineScope {
        if (profiles.isEmpty()) return@coroutineScope emptyMap()
        LiveLogBuffer.i("UrlTest", "Starting direct latency probe for ${profiles.size} nodes (concurrency=$concurrency)")
        val gate = Semaphore(concurrency)
        val pairs = profiles.map { profile ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val ping = withTimeoutOrNull(HARD_PROBE_TIMEOUT_MS + 1000L) {
                        measureProfile(profile)
                    } ?: PING_TIMEOUT
                    onNodeMeasured(profile.id, ping)
                    profile.id to ping
                }
            }
        }.awaitAll()
        val reachable = pairs.count { it.second > 0 }
        LiveLogBuffer.i("UrlTest", "Completed direct probe: $reachable/${profiles.size} reachable")
        pairs.toMap()
    }

    fun matchesAnyToken(profile: VpnProfile, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return false
        val nameLower = profile.name.lowercase()
        val addrLower = profile.address.lowercase()
        return tokens.any { tok -> nameLower.contains(tok) || addrLower.contains(tok) }
    }

    fun filterAutoCandidates(
        profiles: List<VpnProfile>,
        rules: AutoSelectConfig
    ): List<VpnProfile> {
        if (profiles.isEmpty()) return emptyList()
        val afterNoise = if (rules.excludeNoiseNodes) {
            profiles.filterNot { HiddifyNodeHealthTracker.isNoiseNode(it) }.ifEmpty { profiles }
        } else {
            profiles
        }
        val excluded = rules.excludedTokens()
        val afterExclude = if (excluded.isEmpty()) {
            afterNoise
        } else {
            afterNoise.filterNot { p -> matchesAnyToken(p, excluded) }.ifEmpty { afterNoise }
        }
        return if (rules.maxPingMs > 0) {
            val withinCap = afterExclude.filter { it.lastPingMs in 1..rules.maxPingMs }
            if (withinCap.isNotEmpty()) withinCap else afterExclude
        } else {
            afterExclude
        }
    }

    fun prioritizeAutoCandidates(
        candidates: List<VpnProfile>,
        rules: AutoSelectConfig
    ): List<VpnProfile> {
        if (candidates.isEmpty()) return emptyList()
        val preferred = rules.preferredTokens()
        val hasLowPriority = candidates.any { it.lowPriority }
        if (!rules.preferFavorites && preferred.isEmpty() && !hasLowPriority) return candidates
        return candidates.sortedWith(
            compareBy<VpnProfile>(
                { p ->
                    when {
                        p.lowPriority -> 2
                        rules.preferFavorites && p.favorite -> 0
                        else -> 1
                    }
                },
                { p -> if (preferred.isNotEmpty() && matchesAnyToken(p, preferred)) 0 else 1 }
            )
        )
    }

    /**
     * Hiddify-compatible best node selector supporting UrlTest (lowest composite score with
     * tolerance & anti-flap penalty), Fallback (ordered failover with backup safety), and Manual selection.
     */
    fun selectBestNode(
        profiles: List<VpnProfile>,
        mode: SelectionMode,
        currentSelectedId: String?,
        toleranceMs: Int = 50
    ): VpnProfile? = selectBestNode(
        profiles = profiles,
        settings = TunnelSettings(
            selectionMode = mode.key,
            urlTestToleranceMs = toleranceMs
        ),
        currentSelectedId = currentSelectedId
    )

    fun selectBestNode(
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        currentSelectedId: String?,
        nowMs: Long = System.currentTimeMillis()
    ): VpnProfile? {
        if (profiles.isEmpty()) return null
        val current = profiles.firstOrNull { it.id == currentSelectedId }
        val mode = settings.selectionModeEnum
        if (mode == SelectionMode.MANUAL) {
            return current ?: profiles.first()
        }

        val rules = settings.autoSelectConfig
        val filtered = filterAutoCandidates(profiles, rules)
        val reachable = filtered.filter { it.lastPingMs > 0 }
        if (reachable.isEmpty()) {
            val prioritized = prioritizeAutoCandidates(filtered, rules)
            return if (current != null && !current.lowPriority && prioritized.any { it.id == current.id }) {
                current
            } else {
                prioritized.firstOrNull() ?: current ?: profiles.first()
            }
        }

        var pool = reachable
        val nonLow = pool.filterNot { it.lowPriority }
        if (nonLow.isNotEmpty()) {
            pool = nonLow
        }
        if (rules.preferFavorites) {
            val favs = pool.filter { it.favorite }
            if (favs.isNotEmpty()) pool = favs
        }
        val preferred = rules.preferredTokens()
        if (preferred.isNotEmpty()) {
            val matched = pool.filter { matchesAnyToken(it, preferred) }
            if (matched.isNotEmpty()) pool = matched
        }

        val currentInPool = current?.takeIf { c -> pool.any { it.id == c.id } }
        val strategy = rules.strategyEnum

        // When using "Max Speed" with measured internet download speeds, select by actual throughput (Mbps).
        if (strategy == AutoSelectStrategy.MAX_SPEED) {
            val speedCandidates = pool.filter { it.lastSpeedKbps > 0 }
            if (speedCandidates.isNotEmpty()) {
                val fastestBySpeed = speedCandidates.maxWithOrNull(
                    compareBy<VpnProfile>(
                        { HiddifyNodeHealthTracker.effectiveSpeedKbps(it, rules, nowMs) },
                        { -HiddifyNodeHealthTracker.effectiveScoreMs(it, rules, nowMs) }
                    )
                )!!
                if (currentInPool != null && currentInPool.lastSpeedKbps > 0) {
                    val curSpeed = HiddifyNodeHealthTracker.effectiveSpeedKbps(currentInPool, rules, nowMs)
                    val bestSpeed = HiddifyNodeHealthTracker.effectiveSpeedKbps(fastestBySpeed, rules, nowMs)
                    val curHealthy = HiddifyNodeHealthTracker.penaltyMs(currentInPool.id, rules, nowMs) == 0
                    // Keep active node if healthy and within 15% of fastest measured internet throughput
                    if (curHealthy && curSpeed.toLong() * 100L >= bestSpeed.toLong() * 85L) {
                        return currentInPool
                    }
                }
                return fastestBySpeed
            }
        }

        return when (mode) {
            SelectionMode.MANUAL -> current ?: profiles.first()
            SelectionMode.URLTEST -> {
                val fastest = pool.minBy { HiddifyNodeHealthTracker.effectiveScoreMs(it, rules, nowMs) }
                val fastestScore = HiddifyNodeHealthTracker.effectiveScoreMs(fastest, rules, nowMs)
                val baseTolerance = settings.urlTestToleranceMs.coerceIn(10, 5000)
                val effectiveTolerance = when (strategy) {
                    AutoSelectStrategy.MAX_SPEED -> minOf(baseTolerance, 25)
                    AutoSelectStrategy.FEWER_SWITCHES -> maxOf(baseTolerance, 250)
                    else -> baseTolerance
                }
                if (currentInPool != null) {
                    val currentScore = HiddifyNodeHealthTracker.effectiveScoreMs(currentInPool, rules, nowMs)
                    val currentHealthy = HiddifyNodeHealthTracker.penaltyMs(currentInPool.id, rules, nowMs) == 0
                    val keepSticky = strategy == AutoSelectStrategy.FEWER_SWITCHES &&
                        currentHealthy &&
                        (rules.maxPingMs <= 0 || currentInPool.lastPingMs <= rules.maxPingMs) &&
                        (currentScore - fastestScore) <= effectiveTolerance
                    if (keepSticky || (currentScore - fastestScore) <= effectiveTolerance) {
                        currentInPool
                    } else {
                        fastest
                    }
                } else {
                    fastest
                }
            }
            SelectionMode.FALLBACK -> {
                val sortByPing = rules.fallbackSortByPing || strategy == AutoSelectStrategy.MAX_SPEED
                val ordered = if (sortByPing) {
                    pool.sortedBy { HiddifyNodeHealthTracker.effectiveScoreMs(it, rules, nowMs) }
                } else {
                    pool
                }
                val primary = ordered.first()
                val baseFallbackTol = rules.fallbackToleranceMs.coerceIn(50, 5000)
                val effectiveFallbackTol = when (strategy) {
                    AutoSelectStrategy.MAX_SPEED -> minOf(baseFallbackTol, 120)
                    AutoSelectStrategy.FEWER_SWITCHES -> maxOf(baseFallbackTol, 500)
                    else -> baseFallbackTol
                }
                if (currentInPool != null && strategy == AutoSelectStrategy.FEWER_SWITCHES) {
                    val currentHealthy = HiddifyNodeHealthTracker.penaltyMs(currentInPool.id, rules, nowMs) == 0
                    val currentScore = HiddifyNodeHealthTracker.effectiveScoreMs(currentInPool, rules, nowMs)
                    val primaryScore = HiddifyNodeHealthTracker.effectiveScoreMs(primary, rules, nowMs)
                    if (currentHealthy && (currentScore - primaryScore) <= effectiveFallbackTol) {
                        currentInPool
                    } else {
                        primary
                    }
                } else if (sortByPing && currentInPool != null) {
                    val currentScore = HiddifyNodeHealthTracker.effectiveScoreMs(currentInPool, rules, nowMs)
                    val primaryScore = HiddifyNodeHealthTracker.effectiveScoreMs(primary, rules, nowMs)
                    if ((currentScore - primaryScore) <= effectiveFallbackTol) {
                        currentInPool
                    } else {
                        primary
                    }
                } else {
                    primary
                }
            }
        }
    }
}
