package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.model.AutoSelectConfig
import com.example.model.SecurityMode
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object LatencyProber {
    const val PING_UNTESTED = -1
    const val PING_TIMEOUT = -2
    private const val TIMEOUT_MS = 3500
    private val IPV4_LITERAL = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")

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
     * Returns RTT in milliseconds (1..60000) or [PING_TIMEOUT] (-2) when unreachable.
     */
    suspend fun measureProfile(profile: VpnProfile): Int = withContext(Dispatchers.IO) {
        val host = profile.address.trim()
        val port = profile.port.coerceIn(1, 65535)
        if (host.isBlank()) return@withContext PING_TIMEOUT

        return@withContext try {
            val physicalNet = findPhysicalNetwork()
            val address = resolveDirect(host, physicalNet)
            Socket(Proxy.NO_PROXY).use { socket ->
                socket.tcpNoDelay = true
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
                        (sslFactory.createSocket(socket, sni, port, true) as SSLSocket).use { ssl ->
                            ssl.soTimeout = TIMEOUT_MS
                            ssl.startHandshake()
                        }
                    }
                }
                val totalMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                    .toInt().coerceIn(1, 60000)
                if (profile.securityEnum == SecurityMode.TLS) totalMs else tcpMs
            }
        } catch (_: Exception) {
            PING_TIMEOUT
        }
    }

    /**
     * Direct TCP connect latency test to [host]:[port], bypassing any active VPN tunnel or proxy.
     */
    suspend fun measureTcpEndpoint(host: String, port: Int, timeoutMs: Int = 2000): Int =
        withContext(Dispatchers.IO) {
            val trimmed = host.trim()
            if (trimmed.isEmpty() || port !in 1..65535) return@withContext PING_TIMEOUT
            try {
                val physicalNet = findPhysicalNetwork()
                val address = resolveDirect(trimmed, physicalNet)
                Socket(Proxy.NO_PROXY).use { socket ->
                    socket.tcpNoDelay = true
                    if (physicalNet != null) {
                        runCatching { physicalNet.bindSocket(socket) }
                    }
                    val startNs = System.nanoTime()
                    socket.connect(InetSocketAddress(address, port), timeoutMs)
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                        .toInt().coerceIn(1, 60000)
                }
            } catch (_: Exception) {
                PING_TIMEOUT
            }
        }

    private fun resolveDirect(host: String, physicalNet: Network?): InetAddress {
        val clean = host.trim('[', ']')
        if (IPV4_LITERAL.matches(clean) || clean.contains(':')) {
            return InetAddress.getByName(clean)
        }
        val candidates = if (physicalNet != null) {
            runCatching { physicalNet.getAllByName(clean) }.getOrNull()
        } else {
            null
        } ?: InetAddress.getAllByName(clean)

        // Filter out FakeIP addresses (198.18.0.0/15) if a fallback resolver ever returned one
        val real = candidates.filterNot { isFakeIp(it) }.ifEmpty { candidates.toList() }
        return real.firstOrNull { it is Inet4Address } ?: real.first()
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
            cm.allNetworks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }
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
                    val ping = measureProfile(profile)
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
        val excluded = rules.excludedTokens()
        val afterExclude = if (excluded.isEmpty()) {
            profiles
        } else {
            profiles.filterNot { p -> matchesAnyToken(p, excluded) }.ifEmpty { profiles }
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
        if (!rules.preferFavorites && preferred.isEmpty()) return candidates
        return candidates.sortedWith(
            compareBy<VpnProfile>(
                { p -> if (rules.preferFavorites && p.favorite) 0 else 1 },
                { p -> if (preferred.isNotEmpty() && matchesAnyToken(p, preferred)) 0 else 1 }
            )
        )
    }

    /**
     * Hiddify-compatible best node selector supporting UrlTest (lowest latency with tolerance),
     * Fallback (first reachable node or latency-sorted fallback), and Manual selection.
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
        currentSelectedId: String?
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
            return if (current != null && prioritized.any { it.id == current.id }) {
                current
            } else {
                prioritized.firstOrNull() ?: current ?: profiles.first()
            }
        }

        var pool = reachable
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

        return when (mode) {
            SelectionMode.MANUAL -> current ?: profiles.first()
            SelectionMode.URLTEST -> {
                val fastest = pool.minBy { it.lastPingMs }
                val tolerance = settings.urlTestToleranceMs.coerceIn(10, 5000)
                if (currentInPool != null && (currentInPool.lastPingMs - fastest.lastPingMs) <= tolerance) {
                    currentInPool
                } else {
                    fastest
                }
            }
            SelectionMode.FALLBACK -> {
                val ordered = if (rules.fallbackSortByPing) {
                    pool.sortedBy { it.lastPingMs }
                } else {
                    pool
                }
                val primary = ordered.first()
                if (rules.fallbackSortByPing &&
                    currentInPool != null &&
                    (currentInPool.lastPingMs - primary.lastPingMs) <= rules.fallbackToleranceMs.coerceIn(50, 5000)
                ) {
                    currentInPool
                } else {
                    primary
                }
            }
        }
    }
}
