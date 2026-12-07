package com.example.core

import com.example.model.SecurityMode
import com.example.model.SelectionMode
import com.example.model.VpnProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object LatencyProber {
    const val PING_UNTESTED = -1
    const val PING_TIMEOUT = -2
    private const val TIMEOUT_MS = 3500
    private const val TUNNEL_TIMEOUT_MS = 5000
    private const val DEFAULT_TEST_URL = "https://www.gstatic.com/generate_204"

    /**
     * Real TCP connect (and TLS handshake check for TLS nodes) latency measurement.
     * Returns RTT in milliseconds (1..60000) or [PING_TIMEOUT] (-2) when unreachable.
     */
    suspend fun measureProfile(profile: VpnProfile): Int = withContext(Dispatchers.IO) {
        val host = profile.address.trim()
        val port = profile.port.coerceIn(1, 65535)
        if (host.isBlank()) return@withContext PING_TIMEOUT

        val startNs = System.nanoTime()
        return@withContext try {
            Socket().use { socket ->
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host, port), TIMEOUT_MS)
                val tcpMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                    .toInt().coerceIn(1, 60000)

                // For plain TLS (non-Reality) optionally measure handshake freshness if fast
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

    suspend fun measureTcpEndpoint(host: String, port: Int, timeoutMs: Int = 2000): Int =
        withContext(Dispatchers.IO) {
            val startNs = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                }
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                    .toInt().coerceIn(1, 60000)
            } catch (_: Exception) {
                PING_TIMEOUT
            }
        }

    /**
     * Real end-to-end HTTP latency test sent through the active local sing-box `mixed` inbound
     * (`127.0.0.1:<proxyPort>`), verifying actual tunnel forwarding (including delegated Xray-core
     * and Cloudflare WARP outbounds) without local DNS leaks.
     */
    suspend fun measureViaLocalProxy(
        urlStr: String,
        proxyPort: Int = SingBoxConfigCompiler.LOCAL_MIXED_PORT,
        timeoutMs: Int = TUNNEL_TIMEOUT_MS
    ): Int = withContext(Dispatchers.IO) {
        val candidateUrl = urlStr.trim()
            .takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            ?: DEFAULT_TEST_URL
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
        var conn: HttpURLConnection? = null
        val startNs = System.nanoTime()
        return@withContext try {
            conn = (URL(candidateUrl).openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Connection", "close")
                setRequestProperty("User-Agent", "Hasuap/1.0")
            }
            val code = conn.responseCode
            val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                .toInt().coerceIn(1, 60000)
            if (code in 200..399) elapsed else PING_TIMEOUT
        } catch (_: Exception) {
            PING_TIMEOUT
        } finally {
            runCatching { conn?.disconnect() }
        }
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
        LiveLogBuffer.i("UrlTest", "Starting latency probe for ${profiles.size} nodes (concurrency=$concurrency)")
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
        LiveLogBuffer.i("UrlTest", "Completed probe: $reachable/${profiles.size} reachable")
        pairs.toMap()
    }

    /**
     * Hiddify-compatible best node selector supporting UrlTest (lowest latency with tolerance),
     * Fallback (first reachable node), and Manual selection.
     */
    fun selectBestNode(
        profiles: List<VpnProfile>,
        mode: SelectionMode,
        currentSelectedId: String?,
        toleranceMs: Int = 50
    ): VpnProfile? {
        if (profiles.isEmpty()) return null
        val current = profiles.firstOrNull { it.id == currentSelectedId }
        return when (mode) {
            SelectionMode.MANUAL -> current ?: profiles.first()
            SelectionMode.FALLBACK -> {
                profiles.firstOrNull { it.lastPingMs > 0 }
                    ?: current
                    ?: profiles.first()
            }
            SelectionMode.URLTEST -> {
                val fastest = profiles.filter { it.lastPingMs > 0 }.minByOrNull { it.lastPingMs }
                    ?: return current ?: profiles.first()
                if (current != null && current.lastPingMs > 0 &&
                    (current.lastPingMs - fastest.lastPingMs) <= toleranceMs
                ) {
                    current
                } else {
                    fastest
                }
            }
        }
    }
}
