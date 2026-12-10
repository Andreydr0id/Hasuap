package com.example.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException

enum class ServiceCategory {
    VIDEO_MEDIA,
    MESSENGER,
    SOCIAL,
    AI,
    GAMING,
    CUSTOM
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
    val rule: ProbeRule = ProbeRule.STANDARD,
    val fallbackUrls: List<String> = emptyList()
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
    private const val GEMINI_MAX_BODY_BYTES = 1024 * 1024
    private const val GEMINI_MAX_REDIRECTS = 5
    private const val GOOGLE_CONSENT_COOKIE = "SOCS=CAI"
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val GEO_BLOCK_MARKERS = listOf(
        "unsupported_country",
        "unsupported_country_region_territory",
        "unsupported_region",
        "not available in your country",
        "not available in your region",
        "isn't currently supported",
        "is not supported in your country",
        "user location is not supported",
        "unavailable in your location",
        "unavailable in your country",
        "service is not available in your area",
        "недоступен в вашей стране",
        "недоступно в вашей стране",
        "недоступен в вашем регионе",
        "недоступно в вашем регионе",
        "не поддерживается в вашей стране",
        "не поддерживается в вашем регионе",
        "access to this site is restricted"
    )

    private val GEMINI_BLOCKED_URL_MARKERS = listOf(
        "gemini.google.com/faq",
        "gemini.google.com/unsupported",
        "gemini.google.com/not-supported",
        "gemini.google.com/unavailable",
        "support.google.com/gemini/answer/13575153",
        "p=unsupported",
        "not-supported",
        "unsupported",
        "unavailable",
        "region-blocked",
        "google.com/sorry"
    )

    private val GEMINI_GEO_BLOCK_MARKERS = listOf(
        "gemini isn't currently supported",
        "gemini is not currently supported",
        "gemini isn't available in your country",
        "gemini is not available in your country",
        "gemini isn't supported in your country",
        "gemini isn't currently available",
        "isn't currently supported in your country",
        "not currently supported in your country",
        "isn't currently available in your country",
        "not currently available in your country",
        "isn't available where you are",
        "location is not supported",
        "country is not supported",
        "gemini пока не поддерживается",
        "gemini сейчас недоступен",
        "gemini не поддерживается",
        "gemini недоступен в вашей стране",
        "gemini недоступен в вашем регионе",
        "сервис недоступен в вашей стране",
        "gemini.google.com/faq#regions",
        "answer/13575153",
        "bard isn't currently supported"
    )

    // ISO 3166-1 alpha-3 codes where consumer Google Gemini web app is region-locked
    private val GEMINI_BLOCKED_ISO3 = setOf(
        "rus", "blr", "chn", "hkg", "mac", "irn", "prk", "syr", "cub"
    )

    private val GEMINI_REGION_REGEX = Regex(",2,1,200,\\\\?\"([a-z]{3})\\\\?\"")
    private val GEMINI_WIZ_FLAG_REGEX = Regex("""456\d{5},null,(?:true|false)""")
    private val GEMINI_FLAG_ENABLED_REGEX = Regex("""(?:45631641,null,true|"45631641"\s*:\s*true)""")
    private val GEMINI_FLAG_DISABLED_REGEX = Regex("""(?:45631641,null,false|"45631641"\s*:\s*false)""")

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
            url = "https://api.telegram.org/",
            category = ServiceCategory.MESSENGER,
            isPrimary = true,
            fallbackUrls = listOf("https://telegram.org/", "https://web.telegram.org/")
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
            url = "https://www.instagram.com/robots.txt",
            category = ServiceCategory.SOCIAL,
            isPrimary = true,
            fallbackUrls = listOf("https://www.instagram.com/")
        ),
        ServiceTarget(
            id = "whatsapp",
            name = "WhatsApp",
            host = "www.whatsapp.com",
            url = "https://www.whatsapp.com/robots.txt",
            category = ServiceCategory.MESSENGER,
            isPrimary = true,
            fallbackUrls = listOf("https://web.whatsapp.com/", "https://www.whatsapp.com/")
        ),
        ServiceTarget(
            id = "gemini",
            name = "Gemini",
            host = "gemini.google.com",
            url = "https://gemini.google.com/app?hl=en",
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
            url = "https://www.facebook.com/robots.txt",
            category = ServiceCategory.SOCIAL,
            isPrimary = false,
            fallbackUrls = listOf("https://www.facebook.com/")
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
            url = "https://signal.org/",
            category = ServiceCategory.MESSENGER,
            isPrimary = false,
            fallbackUrls = listOf(
                "https://updates.signal.org/android/latest.json",
                "https://support.signal.org/"
            )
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

    const val CUSTOM_TARGET_ID = "custom"
    private val IPV4_LITERAL = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val SAFE_HOST_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$")

    fun initialResults(): List<ServiceCheckResult> =
        targets.map { ServiceCheckResult(target = it) }

    /**
     * Parses and validates a user-provided domain or HTTP(S) URL for per-server matching.
     * Rejects non-HTTP(S) schemes, malformed hosts, loopback, link-local, and private LAN targets.
     */
    fun buildCustomTarget(rawInput: String): ServiceTarget? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || trimmed.length > 256) return null
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) return null

        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val parsed = runCatching { URL(withScheme) }.getOrNull() ?: return null
        val scheme = parsed.protocol.lowercase()
        if (scheme != "https" && scheme != "http") return null

        val host = parsed.host.trim('[', ']').lowercase()
        if (host.isEmpty() || host.length > 253) return null
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return null
        if (isPrivateOrLoopbackHost(host)) return null
        if (!IPV4_LITERAL.matches(host) && !SAFE_HOST_REGEX.matches(host)) return null

        val portPart = if (parsed.port in 1..65535) ":${parsed.port}" else ""
        val pathPart = parsed.path.takeIf { it.isNotBlank() } ?: "/"
        val queryPart = parsed.query?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
        val normalizedUrl = "$scheme://$host$portPart$pathPart$queryPart"

        val inferredRule = when {
            host == "chatgpt.com" || host.endsWith(".chatgpt.com") ||
                host == "openai.com" || host.endsWith(".openai.com") -> ProbeRule.OPENAI_API
            host == "gemini.google.com" -> ProbeRule.GEMINI
            host == "claude.ai" || host.endsWith(".claude.ai") -> ProbeRule.CLAUDE
            host == "netflix.com" || host.endsWith(".netflix.com") -> ProbeRule.NETFLIX
            host == "linkedin.com" || host.endsWith(".linkedin.com") -> ProbeRule.LINKEDIN
            host == "spotify.com" || host.endsWith(".spotify.com") ||
                host == "discord.com" || host.endsWith(".discord.com") -> ProbeRule.STRICT_GEO
            else -> ProbeRule.STANDARD
        }

        val displayName = host.removePrefix("www.")
        return ServiceTarget(
            id = CUSTOM_TARGET_ID,
            name = displayName,
            host = host,
            url = normalizedUrl,
            category = ServiceCategory.CUSTOM,
            isPrimary = false,
            rule = inferredRule
        )
    }

    private fun isPrivateOrLoopbackHost(host: String): Boolean {
        if (host.contains(':')) {
            val h = host.lowercase()
            return h == "::1" || h == "::" || h.startsWith("fe80:") ||
                h.startsWith("fc") || h.startsWith("fd")
        }
        val m = IPV4_LITERAL.matchEntire(host) ?: return false
        val a = m.groupValues[1].toIntOrNull() ?: return true
        val b = m.groupValues[2].toIntOrNull() ?: return true
        val c = m.groupValues[3].toIntOrNull() ?: return true
        val d = m.groupValues[4].toIntOrNull() ?: return true
        if (a > 255 || b > 255 || c > 255 || d > 255) return true
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 100 && b in 64..127) ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            a >= 224
    }

    private val VERIFIED_TLS_REACHABLE_4XX = setOf(400, 401, 403, 404, 405, 429)

    private val cancelDisconnectExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "hasuap-probe-cancel").apply { isDaemon = true }
    }

    suspend fun checkSingle(
        target: ServiceTarget,
        useTunnelProxy: Boolean,
        proxyPort: Int = SingBoxConfigCompiler.LOCAL_MIXED_PORT,
        timeoutMs: Int = TIMEOUT_MS
    ): ServiceCheckResult = withContext(Dispatchers.IO) {
        val activeConn = AtomicReference<HttpURLConnection?>(null)
        val cancelHandle: DisposableHandle? = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                val c = activeConn.getAndSet(null)
                if (c != null) {
                    runCatching { cancelDisconnectExecutor.execute { runCatching { c.disconnect() } } }
                }
            }
        }
        try {
            val proxy = if (useTunnelProxy) {
                Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
            } else {
                Proxy.NO_PROXY
            }
            val primary = probeUrl(target, target.url, proxy, useTunnelProxy, timeoutMs, activeConn)
            if (primary.status == ServiceCheckStatus.AVAILABLE ||
                primary.status == ServiceCheckStatus.GEO_BLOCKED ||
                target.fallbackUrls.isEmpty()
            ) {
                return@withContext primary
            }

            // On primary timeout, cap retries to a single fast alternate host so blocked targets stay responsive.
            val fallbacksToTry = if (primary.failReason == ServiceFailReason.TIMEOUT) {
                target.fallbackUrls.take(1)
            } else {
                target.fallbackUrls
            }
            val fallbackTimeoutMs = if (primary.failReason == ServiceFailReason.TIMEOUT) {
                minOf(timeoutMs, 3000)
            } else {
                minOf(timeoutMs, 3500)
            }

            for (fallbackUrl in fallbacksToTry) {
                currentCoroutineContext().ensureActive()
                val res = probeUrl(target, fallbackUrl, proxy, useTunnelProxy, fallbackTimeoutMs, activeConn)
                if (res.status == ServiceCheckStatus.AVAILABLE ||
                    res.status == ServiceCheckStatus.GEO_BLOCKED
                ) {
                    return@withContext res
                }
            }
            primary
        } finally {
            cancelHandle?.dispose()
            activeConn.set(null)
        }
    }

    private fun probeUrl(
        target: ServiceTarget,
        url: String,
        proxy: Proxy,
        useTunnelProxy: Boolean,
        timeoutMs: Int,
        activeConn: AtomicReference<HttpURLConnection?>? = null
    ): ServiceCheckResult {
        val followRedirects = target.rule == ProbeRule.GEMINI
        val maxRedirects = if (followRedirects) GEMINI_MAX_REDIRECTS else 0
        val maxBodyBytes = if (target.rule == ProbeRule.GEMINI) GEMINI_MAX_BODY_BYTES else MAX_BODY_SNIPPET_BYTES
        val startNs = System.nanoTime()
        val deadlineNs = startNs + TimeUnit.MILLISECONDS.toNanos(
            if (followRedirects) maxOf(timeoutMs.toLong(), 7500L) else timeoutMs.toLong()
        )
        var currentUrl = url
        var redirectsFollowed = 0
        val seenUrls = mutableListOf(url)

        try {
            while (true) {
                val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime())
                    .toInt().coerceAtLeast(1500)
                val parsedUrl = URL(currentUrl)
                val hostLower = parsedUrl.host.lowercase()
                var conn: HttpURLConnection? = null
                try {
                    conn = (parsedUrl.openConnection(proxy) as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = minOf(timeoutMs, remainingMs)
                        readTimeout = minOf(timeoutMs, remainingMs)
                        instanceFollowRedirects = false
                        useCaches = false
                        setRequestProperty("User-Agent", BROWSER_UA)
                        setRequestProperty("Accept", "text/html,application/json,text/plain,*/*")
                        setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                        setRequestProperty("Connection", "close")
                        // Bypass Google's EU cookie-consent interstitial so DE/NL/FI exits load the real Gemini page
                        if (target.rule == ProbeRule.GEMINI &&
                            (hostLower == "google.com" || hostLower.endsWith(".google.com"))
                        ) {
                            setRequestProperty("Cookie", GOOGLE_CONSENT_COOKIE)
                        }
                    }
                    activeConn?.set(conn)

                    val code = conn.responseCode
                    val location = conn.getHeaderField("Location").orEmpty()
                    val verifiedTls = conn is HttpsURLConnection &&
                        runCatching { !conn.cipherSuite.isNullOrBlank() }.getOrDefault(false)
                    val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                        .toInt().coerceIn(1, 60000)

                    if (followRedirects && code in setOf(301, 302, 303, 307, 308) && location.isNotBlank()) {
                        val resolved = runCatching { URL(parsedUrl, location).toString() }.getOrDefault(location)
                        seenUrls.add(resolved)
                        if (isGeminiBlockedUrl(location) || isGeminiBlockedUrl(resolved)) {
                            return ServiceCheckResult(
                                target = target,
                                status = ServiceCheckStatus.GEO_BLOCKED,
                                latencyMs = elapsedMs,
                                httpCode = code,
                                failReason = ServiceFailReason.NONE,
                                viaTunnel = useTunnelProxy
                            )
                        }
                        val resolvedHost = runCatching { URL(resolved).host.trim('[', ']').lowercase() }.getOrDefault("")
                        if (redirectsFollowed < maxRedirects &&
                            resolved.startsWith("https://", ignoreCase = true) &&
                            resolvedHost.isNotEmpty() &&
                            resolvedHost != "localhost" &&
                            !isPrivateOrLoopbackHost(resolvedHost)
                        ) {
                            redirectsFollowed++
                            currentUrl = resolved
                            continue
                        }
                    }

                    val shouldInspectBody = target.rule != ProbeRule.STANDARD || code in 400..499
                    val (snippet, truncated) = if (shouldInspectBody && code != 204) {
                        if (target.rule == ProbeRule.GEMINI) {
                            val bodyTimeoutMs = TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime())
                                .toInt().coerceIn(2500, 6000)
                            runCatching { conn.readTimeout = bodyTimeoutMs }
                        }
                        readSnippet(if (code >= 400) conn.errorStream else conn.inputStream, maxBodyBytes)
                    } else {
                        "" to false
                    }

                    val allLocations = buildString {
                        if (location.isNotBlank()) append(location).append('\n')
                        seenUrls.forEach { append(it).append('\n') }
                    }
                    val (status, reason) = classifyResponse(
                        rule = target.rule,
                        code = code,
                        location = allLocations,
                        bodyLower = snippet,
                        verifiedTls = verifiedTls,
                        bodyTruncated = truncated
                    )
                    return ServiceCheckResult(
                        target = target,
                        status = status,
                        latencyMs = elapsedMs,
                        httpCode = code,
                        failReason = reason,
                        viaTunnel = useTunnelProxy
                    )
                } finally {
                    activeConn?.compareAndSet(conn, null)
                    runCatching { conn?.disconnect() }
                }
            }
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
            return ServiceCheckResult(
                target = target,
                status = ServiceCheckStatus.BLOCKED,
                latencyMs = -1,
                httpCode = 0,
                failReason = reason,
                viaTunnel = useTunnelProxy
            )
        }
    }

    private fun isGeminiBlockedUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        return GEMINI_BLOCKED_URL_MARKERS.any { it in lower }
    }

    private fun normalizeApostrophes(textLower: String): String {
        if (textLower.isEmpty()) return textLower
        if ('&' !in textLower && '\\' !in textLower && '\u2019' !in textLower) return textLower
        return textLower
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("\\u0027", "'")
            .replace("\\x27", "'")
            .replace('\u2019', '\'')
    }

    suspend fun checkAll(
        useTunnelProxy: Boolean,
        proxyPort: Int = SingBoxConfigCompiler.LOCAL_MIXED_PORT,
        concurrency: Int = 6,
        targetList: List<ServiceTarget> = targets,
        onItemResult: (ServiceCheckResult) -> Unit
    ): List<ServiceCheckResult> = coroutineScope {
        val gate = Semaphore(concurrency)
        val mode = if (useTunnelProxy) "tunnel" else "direct"
        LiveLogBuffer.i("ServiceCheck", "Checking ${targetList.size} services ($mode)")
        val results = targetList.map { target ->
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

    internal fun classifyResponse(
        rule: ProbeRule,
        code: Int,
        location: String,
        bodyLower: String,
        verifiedTls: Boolean = true,
        bodyTruncated: Boolean = false
    ): Pair<ServiceCheckStatus, ServiceFailReason> {
        if (code == 451) return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
        val normalizedBody = normalizeApostrophes(bodyLower)
        val hasGeoMarker = normalizedBody.isNotEmpty() && GEO_BLOCK_MARKERS.any { it in normalizedBody }
        val locLower = location.lowercase()

        return when (rule) {
            ProbeRule.OPENAI_API -> when {
                hasGeoMarker -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code == 200 || code == 401 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code == 403 -> ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
                code in 200..399 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }

            ProbeRule.GEMINI -> classifyGemini(code, locLower, normalizedBody, hasGeoMarker, bodyTruncated)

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
                // Over a verified TLS handshake (real origin cert matched, no geo-block marker),
                // client-side 4xx codes (e.g. missing robots.txt/favicon or anti-bot 400/403/429)
                // confirm the service itself answered rather than an ISP/DPI block.
                verifiedTls && code in VERIFIED_TLS_REACHABLE_4XX ->
                    ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code == 403 -> ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
                code >= 500 -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
                else -> ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
            }
        }
    }

    private fun classifyGemini(
        code: Int,
        locLower: String,
        bodyLower: String,
        hasGeoMarker: Boolean,
        bodyTruncated: Boolean
    ): Pair<ServiceCheckStatus, ServiceFailReason> {
        if (code == 403) return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
        if (hasGeoMarker || isGeminiBlockedUrl(locLower)) {
            return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
        }
        if (code !in 200..399) {
            return ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR
        }
        if (bodyLower.isNotEmpty()) {
            if (GEMINI_GEO_BLOCK_MARKERS.any { it in bodyLower }) {
                return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
            }
            val detectedIso3 = GEMINI_REGION_REGEX.find(bodyLower)?.groupValues?.getOrNull(1)
            if (detectedIso3 != null && detectedIso3 in GEMINI_BLOCKED_ISO3) {
                return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
            }
            if (GEMINI_FLAG_DISABLED_REGEX.containsMatchIn(bodyLower)) {
                return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
            }
            val hasEnabledFlag = GEMINI_FLAG_ENABLED_REGEX.containsMatchIn(bodyLower)
            if (hasEnabledFlag) {
                return ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
            }
            // Gemini renders a 200 OK Wiz HTML shell even on region-locked IPs, omitting flag 45631641,null,true
            val isGeminiWizPage = "boq_assistant-bard-web-server" in bodyLower ||
                "wiz_global_data" in bodyLower
            if (isGeminiWizPage && !bodyTruncated && GEMINI_WIZ_FLAG_REGEX.containsMatchIn(bodyLower)) {
                return ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE
            }
        }
        return ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE
    }

    private fun readSnippet(stream: InputStream?, maxBytes: Int): Pair<String, Boolean> {
        if (stream == null) return "" to false
        val out = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
        var truncated = false
        try {
            stream.use { input ->
                val chunk = ByteArray(8 * 1024)
                var total = 0
                while (total < maxBytes) {
                    val toRead = minOf(chunk.size, maxBytes - total)
                    val n = input.read(chunk, 0, toRead)
                    if (n <= 0) break
                    out.write(chunk, 0, n)
                    total += n
                }
                if (total >= maxBytes && input.read() != -1) {
                    truncated = true
                }
            }
        } catch (_: Exception) {
            // Preserve already-received bytes so region-lock markers in partial reads are still detected
            truncated = true
        }
        val text = if (out.size() > 0) String(out.toByteArray(), Charsets.UTF_8).lowercase() else ""
        return text to truncated
    }
}
