package com.example.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

enum class ServiceCategory {
    VIDEO_MEDIA,
    MESSENGER,
    SOCIAL,
    AI,
    GAMING
}

enum class ServiceCheckStatus {
    IDLE,
    CHECKING,
    AVAILABLE,
    GEO_BLOCKED,
    BLOCKED
}

enum class ServiceFailReason {
    NONE,
    TIMEOUT,
    TLS_BLOCK,
    DNS_ERROR,
    CONN_RESET,
    HTTP_ERROR
}

enum class ProbeRule {
    STANDARD,
    OPENAI_API,
    GEMINI,
    CLAUDE,
    NETFLIX,
    STRICT_GEO,
    LINKEDIN
}

data class ServiceTarget(
    val id: String,
    val name: String,
    val host: String,
    val url: String,
    val category: ServiceCategory,
    val isPrimary: Boolean,
    val rule: ProbeRule = ProbeRule.STANDARD
)

data class ServiceCheckResult(
    val target: ServiceTarget,
    val status: ServiceCheckStatus = ServiceCheckStatus.IDLE,
    val latencyMs: Int = -1,
    val httpCode: Int = 0,
    val failReason: ServiceFailReason = ServiceFailReason.NONE,
    val viaTunnel: Boolean = false
)

/**
 * Probes real HTTPS availability and regional accessibility for popular services blocked or
 * geo-restricted in Russia (YouTube, Telegram, Discord, X, Instagram, WhatsApp, Gemini, ChatGPT,
 * Steam, and others).
 *
 * When [useTunnelProxy] is true, traffic is explicitly routed through the active local sing-box
 * `mixed` inbound (`127.0.0.1:2080`), testing full end-to-end forwarding through sing-box,
 * delegated Xray-core, or Cloudflare WARP without local DNS leaks. Because Hasuap's own UID is
 * excluded from the Android TUN device, [useTunnelProxy] = false reliably probes the direct ISP
 * connection even while the VPN is connected.
 */
object ServiceReachabilityChecker {

    private const val TIMEOUT_MS = 5500
    private const val MAX_BODY_SNIPPET_BYTES = 12 * 1024
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val GEO_BLOCK_MARKERS = listOf(
        "unsupported_country",
        "unsupported_country_region_territory",
        "not available in your country",
        "not available in your region",
        "isn't currently supported",
        "is not supported in your country",
        "unavailable in your location",
        "unavailable in your country",
        "service is not available in your area",
        "недоступен в вашей стране",
        "не поддерживается в вашей стране",
        "access to this site is restricted"
    )

    val targets: List<ServiceTarget> = listOf(
        // Primary 10 (9 explicitly requested + Claude for a balanced 5x2 grid)
        ServiceTarget(
            id = "youtube",
            name = "YouTube",
            host = "www.youtube.com",
            url = "https://www.youtube.com/generate_204",
            category = ServiceCategory.VIDEO_MEDIA,
            isPrimary = true
        ),
        ServiceTarget(
            id = "telegram",
            name = "Telegram",
            host = "telegram.org",
            url = "https://telegram.org/robots.txt",
            category = ServiceCategory.MESSENGER,
            isPrimary = true
        ),
        ServiceTarget(
            id = "discord",
            name = "Discord",
            host = "discord.com",
            url = "https://discord.com/api/v10/gateway",
            category = ServiceCategory.MESSENGER,
            isPrimary = true,
            rule = ProbeRule.STRICT_GEO
        ),
        ServiceTarget(
            id = "x",
            name = "X (Twitter)",
            host = "x.com",
            url = "https://x.com/robots.txt",
            category = ServiceCategory.SOCIAL,
            isPrimary = true
        ),
        ServiceTarget(
            id = "instagram",
            name = "Instagram",
            host = "www.instagram.com",
            url = "https://www.instagram.com/favicon.ico",
            category = ServiceCategory.SOCIAL,
            isPrimary = true
        ),
        ServiceTarget(
            id = "whatsapp",
            name = "WhatsApp",
            host = "www.whatsapp.com",
            url = "https://www.whatsapp.com/favicon.ico",
            category = ServiceCategory.MESSENGER,
            isPrimary = true
        ),
        ServiceTarget(
            id = "gemini",
            name = "Gemini",
            host = "gemini.google.com",
            url = "https://gemini.google.com/app",
            category = ServiceCategory.AI,
            isPrimary = true,
            rule = ProbeRule.GEMINI
        ),
        ServiceTarget(
            id = "chatgpt",
            name = "ChatGPT",
            host = "api.openai.com",
            url = "https://api.openai.com/v1/models",
            category = ServiceCategory.AI,
            isPrimary = true,
            rule = ProbeRule.OPENAI_API
        ),
        ServiceTarget(
            id = "steam",
            name = "Steam",
            host = "steamcommunity.com",
            url = "https://steamcommunity.com/robots.txt",
            category = ServiceCategory.GAMING,
            isPrimary = true
        ),
        ServiceTarget(
            id = "claude",
            name = "Claude",
            host = "claude.ai",
            url = "https://claude.ai/robots.txt",
            category = ServiceCategory.AI,
            isPrimary = true,
            rule = ProbeRule.CLAUDE
        ),
        // Extended 8 RF-blocked / geo-restricted services (18 total: 9x2 phone, 6x3 tablet)
        ServiceTarget(
            id = "spotify",
            name = "Spotify",
            host = "open.spotify.com",
            url = "https://open.spotify.com/robots.txt",
            category = ServiceCategory.VIDEO_MEDIA,
            isPrimary = false,
            rule = ProbeRule.STRICT_GEO
        ),
        ServiceTarget(
            id = "facebook",
            name = "Facebook",
            host = "www.facebook.com",
            url = "https://www.facebook.com/favicon.ico",
            category = ServiceCategory.SOCIAL,
            isPrimary = false
        ),
        ServiceTarget(
            id = "tiktok",
            name = "TikTok",
            host = "www.tiktok.com",
            url = "https://www.tiktok.com/robots.txt",
            category = ServiceCategory.VIDEO_MEDIA,
            isPrimary = false
        ),
        ServiceTarget(
            id = "netflix",
            name = "Netflix",
            host = "www.netflix.com",
            url = "https://www.netflix.com/title/81280792",
            category = ServiceCategory.VIDEO_MEDIA,
            isPrimary = false,
            rule = ProbeRule.NETFLIX
        ),
        ServiceTarget(
            id = "twitch",
            name = "Twitch",
            host = "www.twitch.tv",
            url = "https://www.twitch.tv/robots.txt",
            category = ServiceCategory.VIDEO_MEDIA,
            isPrimary = false
        ),
        ServiceTarget(
            id = "soundcloud",
            name = "SoundCloud",
            host = "soundcloud.com",
            url = "https://soundcloud.com/robots.txt",
            category = ServiceCategory.VIDEO_MEDIA,
            isPrimary = false
        ),
        ServiceTarget(
            id = "signal",
            name = "Signal",
            host = "signal.org",
            url = "https://signal.org/robots.txt",
            category = ServiceCategory.MESSENGER,
            isPrimary = false
        ),
        ServiceTarget(
            id = "linkedin",
            name = "LinkedIn",
            host = "www.linkedin.com",
            url = "https://www.linkedin.com/robots.txt",
            category = ServiceCategory.SOCIAL,
            isPrimary = false,
            rule = ProbeRule.LINKEDIN
        )
    )

    fun initialResults(): List<ServiceCheckResult> =
        targets.map { ServiceCheckResult(target = it) }

    suspend fun checkSingle(
        target: ServiceTarget,
        useTunnelProxy: Boolean,
        proxyPort: Int = SingBoxConfigCompiler.LOCAL_MIXED_PORT
    ): ServiceCheckResult = withContext(Dispatchers.IO) {
        val proxy = if (useTunnelProxy) {
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
        } else {
            Proxy.NO_PROXY
        }
        var conn: HttpURLConnection? = null
        val startNs = System.nanoTime()
        try {
            conn = (URL(target.url).openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", BROWSER_UA)
                setRequestProperty("Accept", "text/html,application/json,text/plain,*/*")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Connection", "close")
            }

            val code = conn.responseCode
            val location = conn.getHeaderField("Location").orEmpty()
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                .toInt().coerceIn(1, 60000)

            val shouldInspectBody = target.rule != ProbeRule.STANDARD || code in 400..499
            val snippet = if (shouldInspectBody && code != 204) {
                readSnippet(if (code >= 400) conn.errorStream else conn.inputStream)
            } else {
                ""
            }

            val (status, reason) = classifyResponse(target.rule, code, location, snippet)
            ServiceCheckResult(
                target = target,
                status = status,
                latencyMs = elapsedMs,
                httpCode = code,
                failReason = reason,
                viaTunnel = useTunnelProxy
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val reason = when (e) {
                is SocketTimeoutException -> ServiceFailReason.TIMEOUT
                is SSLException -> ServiceFailReason.TLS_BLOCK
                is UnknownHostException -> ServiceFailReason.DNS_ERROR
                is ConnectException, is SocketException -> ServiceFailReason.CONN_RESET
                else -> {
                    val msg = e.message.orEmpty().lowercase()
                    when {
                        "timeout" in msg || "timed out" in msg -> ServiceFailReason.TIMEOUT
                        "ssl" in msg || "tls" in msg || "handshake" in msg -> ServiceFailReason.TLS_BLOCK
                        "resolve" in msg || "dns" in msg -> ServiceFailReason.DNS_ERROR
                        else -> ServiceFailReason.CONN_RESET
                    }
                }
            }
            ServiceCheckResult(
                target = target,
                status = ServiceCheckStatus.BLOCKED,
                latencyMs = -1,
                httpCode = 0,
                failReason = reason,
                viaTunnel = useTunnelProxy
            )
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    suspend fun checkAll(
        useTunnelProxy: Boolean,
        proxyPort: Int = SingBoxConfigCompiler.LOCAL_MIXED_PORT,
        concurrency: Int = 6,
        onItemResult: (ServiceCheckResult) -> Unit
    ): List<ServiceCheckResult> = coroutineScope {
        val gate = Semaphore(concurrency)
        val mode = if (useTunnelProxy) "tunnel" else "direct"
        LiveLogBuffer.i("ServiceCheck", "Checking ${targets.size} services ($mode)")
        val results = targets.map { target ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val res = checkSingle(target, useTunnelProxy, proxyPort)
                    onItemResult(res)
                    res
                }
            }
        }.awaitAll()
        val ok = results.count { it.status == ServiceCheckStatus.AVAILABLE }
        val geo = results.count { it.status == ServiceCheckStatus.GEO_BLOCKED }
        val blocked = results.count { it.status == ServiceCheckStatus.BLOCKED }
        LiveLogBuffer.i(
            "ServiceCheck",
            "Done ($mode): ok=$ok, geo=$geo, blocked=$blocked / ${results.size}"
        )
        results
    }

    private fun classifyResponse(
        rule: ProbeRule,
        code: Int,
        location: String,
        bodyLower: String
    ): Pair<ServiceCheckStatus, ServiceFailReason> {
        if (code == 451) return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
        val hasGeoMarker = bodyLower.isNotEmpty() && GEO_BLOCK_MARKERS.any { it in bodyLower }
        val locLower = location.lowercase()

        return when (rule) {
            ProbeRule.OPENAI_API -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code == 200 || code == 401 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code == 403 -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code in 200..399 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }

            ProbeRule.GEMINI -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                "gemini.google.com/faq" in locLower ||
                    "not-supported" in locLower ||
                    "unsupported" in locLower ||
                    "google.com/sorry" in locLower ->
                    ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code in 200..399 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code == 403 -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }

            ProbeRule.CLAUDE -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                "unavailable" in locLower -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code in 200..399 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code == 403 -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }

            ProbeRule.NETFLIX -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code in 200..399 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code == 403 || code == 404 -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }

            ProbeRule.STRICT_GEO -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code in 200..399 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code == 403 -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }

            ProbeRule.LINKEDIN -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                // LinkedIn responds 999 to automated clients even when fully reachable
                code in 200..399 || code == 999 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }

            ProbeRule.STANDARD -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code in 200..399 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                // Many platforms return 403 to headless/non-cookie GET on robots.txt once TLS succeeded
                code == 403 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code >= 500 -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }
        }
    }

    private fun readSnippet(stream: InputStream?): String {
        if (stream == null) return ""
        return runCatching {
            stream.use { input ->
                val buf = ByteArray(MAX_BODY_SNIPPET_BYTES)
                var offset = 0
                while (offset < buf.size) {
                    val n = input.read(buf, offset, buf.size - offset)
                    if (n <= 0) break
                    offset += n
                }
                String(buf, 0, offset, Charsets.UTF_8).lowercase()
            }
        }.getOrDefault("")
    }
}
