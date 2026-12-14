package com.example.model

import androidx.annotation.Keep
import com.example.core.ServiceReachabilityChecker
import com.example.core.ServiceTarget
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ProtocolType(val key: String, val label: String) {
    VLESS("vless", "VLESS"),
    VMESS("vmess", "VMess"),
    TROJAN("trojan", "Trojan"),
    SHADOWSOCKS("shadowsocks", "Shadowsocks"),
    HYSTERIA2("hysteria2", "Hysteria2"),
    WIREGUARD("wireguard", "WireGuard"),
    WARP("warp", "WARP");

    companion object {
        fun fromKey(raw: String?): ProtocolType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: VLESS
    }
}

enum class SecurityMode(val key: String, val label: String) {
    NONE("none", "None"),
    TLS("tls", "TLS"),
    REALITY("reality", "Reality");

    companion object {
        fun fromKey(raw: String?): SecurityMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class TransportType(val key: String, val label: String) {
    TCP("tcp", "TCP"),
    WS("ws", "WebSocket"),
    GRPC("grpc", "gRPC"),
    HTTPUPGRADE("httpupgrade", "HTTPUpgrade"),
    H2("h2", "HTTP/2"),
    XHTTP("xhttp", "xHTTP"),
    UDP("udp", "UDP");

    companion object {
        fun fromKey(raw: String?): TransportType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: TCP
    }
}

enum class SelectionMode(val key: String) {
    URLTEST("urltest"),
    FALLBACK("fallback"),
    MANUAL("manual");

    companion object {
        fun fromKey(raw: String?): SelectionMode =
            entries.firstOrNull { it.key == raw } ?: URLTEST
    }
}

enum class AutoSelectStrategy(val key: String) {
    HIDDIFY("hiddify"),
    MAX_SPEED("max_speed"),
    FEWER_SWITCHES("fewer_switches"),
    CUSTOM("custom");

    companion object {
        fun fromKey(raw: String?): AutoSelectStrategy =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: HIDDIFY
    }
}

enum class IncyPreset(val key: String) {
    BALANCED("balanced"),
    ANTI_DPI("anti_dpi"),
    WARP_CHAIN("warp_chain"),
    REGIONAL("regional"),
    GLOBAL("global"),
    CUSTOM("custom");

    companion object {
        fun fromKey(raw: String?): IncyPreset =
            entries.firstOrNull { it.key == raw } ?: BALANCED
    }
}

enum class WarpMode(val key: String) {
    DIRECT("direct"),
    WARP_TO_PROXY("warp_to_proxy"),
    PROXY_TO_WARP("proxy_to_warp"),
    WARP_IN_WARP("warp_in_warp");

    companion object {
        fun fromKey(raw: String?): WarpMode =
            entries.firstOrNull { it.key == raw } ?: PROXY_TO_WARP
    }
}

enum class SplitTunnelMode(val key: String) {
    ALL("all"),
    BYPASS("bypass"),
    ONLY("only");

    companion object {
        fun fromKey(raw: String?): SplitTunnelMode =
            entries.firstOrNull { it.key == raw } ?: ALL
    }
}

enum class TunStack(val key: String) {
    SYSTEM("system"),
    GVISOR("gvisor"),
    MIXED("mixed");

    companion object {
        fun fromKey(raw: String?): TunStack =
            entries.firstOrNull { it.key == raw } ?: MIXED
    }
}

enum class Ipv6Mode(val key: String) {
    DISABLE("disable"),
    PREFER_IPV4("prefer_ipv4"),
    PREFER_IPV6("prefer_ipv6"),
    IPV4_ONLY("ipv4_only");

    companion object {
        fun fromKey(raw: String?): Ipv6Mode =
            entries.firstOrNull { it.key == raw } ?: PREFER_IPV4
    }
}

enum class RuleMatchType(val key: String, val label: String) {
    DOMAIN("domain", "Domain"),
    DOMAIN_SUFFIX("domain_suffix", "Suffix"),
    DOMAIN_KEYWORD("domain_keyword", "Keyword"),
    IP_CIDR("ip_cidr", "IP CIDR"),
    PORT("port", "Port");

    companion object {
        fun fromKey(raw: String?): RuleMatchType =
            entries.firstOrNull { it.key == raw } ?: DOMAIN_SUFFIX
    }
}

enum class RuleAction(val key: String) {
    PROXY("proxy"),
    DIRECT("direct"),
    BLOCK("block");

    companion object {
        fun fromKey(raw: String?): RuleAction =
            entries.firstOrNull { it.key == raw } ?: DIRECT
    }
}

@Keep
@IgnoreExtraProperties
data class VpnProfile(
    @DocumentId val id: String = "",
    val name: String = "",
    val protocol: String = ProtocolType.VLESS.key,
    val address: String = "",
    val port: Int = 443,
    val uuid: String = "",
    val flow: String = "",
    val security: String = SecurityMode.NONE.key,
    val sni: String = "",
    val fingerprint: String = "chrome",
    val publicKey: String = "",
    val shortId: String = "",
    val spiderX: String = "",
    val transport: String = TransportType.TCP.key,
    val transportPath: String = "",
    val transportHost: String = "",
    val serviceName: String = "",
    val alpn: String = "",
    val allowInsecure: Boolean = false,
    val extraParams: Map<String, String>? = null,
    val subscriptionId: String? = null,
    val rawUri: String = "",
    val favorite: Boolean = false,
    val lowPriority: Boolean = false,
    val lastPingMs: Int = -1,
    val lastSpeedKbps: Int = -1,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val protocolEnum: ProtocolType get() = ProtocolType.fromKey(protocol)
    val securityEnum: SecurityMode get() = SecurityMode.fromKey(security)
    val transportEnum: TransportType get() = TransportType.fromKey(transport)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("name", name.trim().ifEmpty { "$address:$port" }.take(160))
        put("protocol", ProtocolType.fromKey(protocol).key)
        put("address", address.trim().take(255))
        put("port", port.coerceIn(1, 65535))
        put("uuid", uuid.take(512))
        put("flow", flow.take(64))
        put("security", SecurityMode.fromKey(security).key)
        put("sni", sni.take(255))
        put("fingerprint", fingerprint.take(64))
        put("publicKey", publicKey.take(256))
        put("shortId", shortId.take(64))
        put("spiderX", spiderX.take(256))
        put("transport", TransportType.fromKey(transport).key)
        put("transportPath", transportPath.take(512))
        put("transportHost", transportHost.take(255))
        put("serviceName", serviceName.take(255))
        put("alpn", alpn.take(128))
        put("allowInsecure", allowInsecure)
        extraParams?.takeIf { it.isNotEmpty() }?.let { map ->
            put("extraParams", map.entries.take(24).associate { it.key.take(64) to it.value.take(512) })
        }
        subscriptionId?.takeIf { it.isNotBlank() }?.let {
            put("subscriptionId", it.take(128))
        }
        put("rawUri", rawUri.take(4096))
        put("favorite", favorite)
        put("lowPriority", lowPriority)
        put("lastPingMs", lastPingMs.coerceIn(-2, 60000))
        put("lastSpeedKbps", lastSpeedKbps.coerceIn(-2, 5_000_000))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = toCreateMap()
        .filterKeys { it != "createdAt" }
}

data class ProxySpeedResult(
    val pingMs: Int = -1,
    val speedKbps: Int = -1
)

@Keep
@IgnoreExtraProperties
data class Subscription(
    @DocumentId val id: String = "",
    val name: String = "",
    val url: String = "",
    val autoUpdateHours: Int = 12,
    val enabled: Boolean = true,
    val webPageUrl: String = "",
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireEpochSec: Long = 0L,
    val nodeCount: Int = 0,
    val lastUpdatedEpochSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("name", name.trim().ifEmpty { "Subscription" }.take(160))
        put("url", url.trim().take(2048))
        put("autoUpdateHours", autoUpdateHours.coerceIn(0, 720))
        put("enabled", enabled)
        put("webPageUrl", webPageUrl.trim().take(2048))
        put("uploadBytes", uploadBytes.coerceAtLeast(0L))
        put("downloadBytes", downloadBytes.coerceAtLeast(0L))
        put("totalBytes", totalBytes.coerceAtLeast(0L))
        put("expireEpochSec", expireEpochSec.coerceAtLeast(0L))
        put("nodeCount", nodeCount.coerceIn(0, 5000))
        put("lastUpdatedEpochSec", lastUpdatedEpochSec.coerceAtLeast(0L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toRefreshMap(): Map<String, Any> = buildMap {
        put("uploadBytes", uploadBytes.coerceAtLeast(0L))
        put("downloadBytes", downloadBytes.coerceAtLeast(0L))
        put("totalBytes", totalBytes.coerceAtLeast(0L))
        put("expireEpochSec", expireEpochSec.coerceAtLeast(0L))
        put("nodeCount", nodeCount.coerceIn(0, 5000))
        put("lastUpdatedEpochSec", lastUpdatedEpochSec.coerceAtLeast(0L))
        val cleanWeb = webPageUrl.trim().take(2048)
        if (cleanWeb.isNotEmpty()) {
            put("webPageUrl", cleanWeb)
        }
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = toCreateMap().filterKeys { it != "createdAt" }
}

@Keep
@IgnoreExtraProperties
data class RoutingRule(
    @DocumentId val id: String = "",
    val label: String = "",
    val matchType: String = RuleMatchType.DOMAIN_SUFFIX.key,
    val pattern: String = "",
    val action: String = RuleAction.DIRECT.key,
    val enabled: Boolean = true,
    val priority: Int = 100,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val matchTypeEnum: RuleMatchType get() = RuleMatchType.fromKey(matchType)
    val actionEnum: RuleAction get() = RuleAction.fromKey(action)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "label" to label.trim().ifEmpty { pattern.trim() }.take(120),
        "matchType" to RuleMatchType.fromKey(matchType).key,
        "pattern" to pattern.trim().take(255),
        "action" to RuleAction.fromKey(action).key,
        "enabled" to enabled,
        "priority" to priority.coerceIn(0, 10000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = toCreateMap().filterKeys { it != "createdAt" }
}

@Keep
data class TlsTricksConfig(
    val fragmentEnabled: Boolean = false,
    val fragmentPackets: String = "tlshello",
    val fragmentLength: String = "10-30",
    val fragmentInterval: String = "10-20",
    val recordFragmentEnabled: Boolean = false,
    val mixedCaseSni: Boolean = false,
    val paddingEnabled: Boolean = false,
    val paddingSize: String = "100-200",
    val utlsFingerprint: String = "chrome",
    val echEnabled: Boolean = false,
    val echConfig: String = "",
    val alpn: String = "h2,http/1.1",
    val allowInsecure: Boolean = false,
    val muxEnabled: Boolean = false,
    val muxProtocol: String = "h2mux",
    val muxMaxStreams: Int = 8,
    val muxPadding: Boolean = true,
    val brutalEnabled: Boolean = false,
    val brutalUpMbps: Int = 100,
    val brutalDownMbps: Int = 100
) {
    fun toMap(): Map<String, Any> = mapOf(
        "fragmentEnabled" to fragmentEnabled,
        "fragmentPackets" to fragmentPackets.take(32),
        "fragmentLength" to fragmentLength.take(32),
        "fragmentInterval" to fragmentInterval.take(32),
        "recordFragmentEnabled" to recordFragmentEnabled,
        "mixedCaseSni" to mixedCaseSni,
        "paddingEnabled" to paddingEnabled,
        "paddingSize" to paddingSize.take(32),
        "utlsFingerprint" to utlsFingerprint.take(64),
        "echEnabled" to echEnabled,
        "echConfig" to echConfig.take(512),
        "alpn" to alpn.take(128),
        "allowInsecure" to allowInsecure,
        "muxEnabled" to muxEnabled,
        "muxProtocol" to muxProtocol.take(32),
        "muxMaxStreams" to muxMaxStreams.coerceIn(1, 64),
        "muxPadding" to muxPadding,
        "brutalEnabled" to brutalEnabled,
        "brutalUpMbps" to brutalUpMbps.coerceIn(1, 10000),
        "brutalDownMbps" to brutalDownMbps.coerceIn(1, 10000)
    )

    companion object {
        fun fromMap(map: Map<*, *>?): TlsTricksConfig {
            if (map == null) return TlsTricksConfig()
            return TlsTricksConfig(
                fragmentEnabled = map["fragmentEnabled"] as? Boolean ?: false,
                fragmentPackets = map["fragmentPackets"] as? String ?: "tlshello",
                fragmentLength = map["fragmentLength"] as? String ?: "10-30",
                fragmentInterval = map["fragmentInterval"] as? String ?: "10-20",
                recordFragmentEnabled = map["recordFragmentEnabled"] as? Boolean ?: false,
                mixedCaseSni = map["mixedCaseSni"] as? Boolean ?: false,
                paddingEnabled = map["paddingEnabled"] as? Boolean ?: false,
                paddingSize = map["paddingSize"] as? String ?: "100-200",
                utlsFingerprint = map["utlsFingerprint"] as? String ?: "chrome",
                echEnabled = map["echEnabled"] as? Boolean ?: false,
                echConfig = map["echConfig"] as? String ?: "",
                alpn = map["alpn"] as? String ?: "h2,http/1.1",
                allowInsecure = map["allowInsecure"] as? Boolean ?: false,
                muxEnabled = map["muxEnabled"] as? Boolean ?: false,
                muxProtocol = map["muxProtocol"] as? String ?: "h2mux",
                muxMaxStreams = (map["muxMaxStreams"] as? Number)?.toInt() ?: 8,
                muxPadding = map["muxPadding"] as? Boolean ?: true,
                brutalEnabled = map["brutalEnabled"] as? Boolean ?: false,
                brutalUpMbps = (map["brutalUpMbps"] as? Number)?.toInt() ?: 100,
                brutalDownMbps = (map["brutalDownMbps"] as? Number)?.toInt() ?: 100
            )
        }
    }
}

@Keep
data class WarpConfig(
    val enabled: Boolean = false,
    val mode: String = WarpMode.PROXY_TO_WARP.key,
    val endpoint: String = "162.159.192.1:2408",
    val privateKey: String = "",
    val peerPublicKey: String = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
    val ipv4: String = "172.16.0.2/32",
    val ipv6: String = "",
    val reserved: String = "0,0,0",
    val clientId: String = "",
    val licenseKey: String = "",
    val mtu: Int = 1280,
    val noiseEnabled: Boolean = true,
    val noiseMode: String = "m4",
    val noiseCount: String = "5-10",
    val noiseSize: String = "10-30",
    val noiseDelay: String = "10-20"
) {
    val modeEnum: WarpMode get() = WarpMode.fromKey(mode)
    val hasCredentials: Boolean get() = privateKey.isNotBlank() && peerPublicKey.isNotBlank()

    fun reservedBytesList(): List<Int> =
        reserved.split(",")
            .mapNotNull { it.trim().toIntOrNull()?.coerceIn(0, 255) }
            .take(3)
            .ifEmpty { listOf(0, 0, 0) }

    fun toMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "mode" to WarpMode.fromKey(mode).key,
        "endpoint" to endpoint.take(128),
        "privateKey" to privateKey.take(128),
        "peerPublicKey" to peerPublicKey.take(128),
        "ipv4" to ipv4.take(64),
        "ipv6" to ipv6.take(128),
        "reserved" to reserved.take(32),
        "clientId" to clientId.take(128),
        "licenseKey" to licenseKey.take(128),
        "mtu" to mtu.coerceIn(1200, 1500),
        "noiseEnabled" to noiseEnabled,
        "noiseMode" to noiseMode.take(16),
        "noiseCount" to noiseCount.take(32),
        "noiseSize" to noiseSize.take(32),
        "noiseDelay" to noiseDelay.take(32)
    )

    companion object {
        fun fromMap(map: Map<*, *>?): WarpConfig {
            if (map == null) return WarpConfig()
            return WarpConfig(
                enabled = map["enabled"] as? Boolean ?: false,
                mode = map["mode"] as? String ?: WarpMode.PROXY_TO_WARP.key,
                endpoint = map["endpoint"] as? String ?: "162.159.192.1:2408",
                privateKey = map["privateKey"] as? String ?: "",
                peerPublicKey = map["peerPublicKey"] as? String
                    ?: "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
                ipv4 = map["ipv4"] as? String ?: "172.16.0.2/32",
                ipv6 = map["ipv6"] as? String ?: "",
                reserved = map["reserved"] as? String ?: "0,0,0",
                clientId = map["clientId"] as? String ?: "",
                licenseKey = map["licenseKey"] as? String ?: "",
                mtu = (map["mtu"] as? Number)?.toInt() ?: 1280,
                noiseEnabled = map["noiseEnabled"] as? Boolean ?: true,
                noiseMode = map["noiseMode"] as? String ?: "m4",
                noiseCount = map["noiseCount"] as? String ?: "5-10",
                noiseSize = map["noiseSize"] as? String ?: "10-30",
                noiseDelay = map["noiseDelay"] as? String ?: "10-20"
            )
        }
    }
}

@Keep
data class RoutingFlags(
    val bypassLan: Boolean = true,
    val bypassRegion: Boolean = true,
    val blockAds: Boolean = true,
    val blockQuic: Boolean = false,
    val globalProxy: Boolean = false,
    val regionCode: String = "ru"
) {
    fun toMap(): Map<String, Any> = mapOf(
        "bypassLan" to bypassLan,
        "bypassRegion" to bypassRegion,
        "blockAds" to blockAds,
        "blockQuic" to blockQuic,
        "globalProxy" to globalProxy,
        "regionCode" to regionCode.lowercase().take(8).ifBlank { "ru" }
    )

    companion object {
        fun fromMap(map: Map<*, *>?): RoutingFlags {
            if (map == null) return RoutingFlags()
            return RoutingFlags(
                bypassLan = map["bypassLan"] as? Boolean ?: true,
                bypassRegion = map["bypassRegion"] as? Boolean ?: true,
                blockAds = map["blockAds"] as? Boolean ?: true,
                blockQuic = map["blockQuic"] as? Boolean ?: false,
                globalProxy = map["globalProxy"] as? Boolean ?: false,
                regionCode = map["regionCode"] as? String ?: "ru"
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AutoSelectConfig(
    val strategy: String = AutoSelectStrategy.HIDDIFY.key,
    val preferFavorites: Boolean = false,
    val fallbackSortByPing: Boolean = false,
    val fallbackToleranceMs: Int = 300,
    val maxPingMs: Int = 0,
    val autoProbeOnConnect: Boolean = true,
    val interruptConnectionsOnSwitch: Boolean = false,
    val realProxyUrlTest: Boolean = true,
    val pingTtlSec: Int = DEFAULT_PING_TTL_SEC,
    val antiFlapPenalty: Boolean = true,
    val excludeNoiseNodes: Boolean = true,
    val preferredRegions: String = "",
    val excludeNameKeywords: String = "",
    val targetServiceId: String = "",
    val targetServiceUrl: String = ""
) {
    val strategyEnum: AutoSelectStrategy get() = AutoSelectStrategy.fromKey(strategy)

    fun preferredTokens(): List<String> = parseKeywords(preferredRegions)
    fun excludedTokens(): List<String> = parseKeywords(excludeNameKeywords)

    fun hasTargetService(): Boolean =
        targetServiceId.isNotBlank() || targetServiceUrl.isNotBlank()

    fun resolveTargetService(customServiceTiles: List<CustomServiceTile> = emptyList()): ServiceTarget? {
        val cleanId = targetServiceId.trim()
        val cleanUrl = targetServiceUrl.trim()
        if (cleanId.isEmpty() && cleanUrl.isEmpty()) return null
        if (cleanId == ServiceReachabilityChecker.CUSTOM_TARGET_ID || (cleanId.isEmpty() && cleanUrl.isNotEmpty())) {
            return ServiceReachabilityChecker.buildCustomTarget(cleanUrl)
        }
        return ServiceReachabilityChecker.targets.firstOrNull { it.id == cleanId }
            ?: customServiceTiles.mapNotNull { it.toServiceTarget() }.firstOrNull { it.id == cleanId }
            ?: cleanUrl.takeIf { it.isNotBlank() }?.let { ServiceReachabilityChecker.buildCustomTarget(it) }
    }

    fun targetCacheKey(customServiceTiles: List<CustomServiceTile> = emptyList()): String? {
        val resolved = resolveTargetService(customServiceTiles) ?: return null
        return "${resolved.id}:${resolved.url}"
    }

    fun sanitizedPingTtlSec(): Int = pingTtlSec.coerceIn(0, 86400)

    fun toMap(): Map<String, Any> = mapOf(
        "strategy" to AutoSelectStrategy.fromKey(strategy).key,
        "preferFavorites" to preferFavorites,
        "fallbackSortByPing" to fallbackSortByPing,
        "fallbackToleranceMs" to fallbackToleranceMs.coerceIn(50, 5000),
        "maxPingMs" to maxPingMs.coerceIn(0, 10000),
        "autoProbeOnConnect" to autoProbeOnConnect,
        "interruptConnectionsOnSwitch" to interruptConnectionsOnSwitch,
        "realProxyUrlTest" to realProxyUrlTest,
        "pingTtlSec" to sanitizedPingTtlSec(),
        "antiFlapPenalty" to antiFlapPenalty,
        "excludeNoiseNodes" to excludeNoiseNodes,
        "preferredRegions" to preferredRegions.trim().take(240),
        "excludeNameKeywords" to excludeNameKeywords.trim().take(240),
        "targetServiceId" to targetServiceId.trim().take(80),
        "targetServiceUrl" to targetServiceUrl.trim().take(320)
    )

    companion object {
        const val DEFAULT_PING_TTL_SEC = 300
        const val HIDDIFY_DEFAULT_ENDPOINT = "https://cp.cloudflare.com/generate_204"

        fun parseKeywords(raw: String): List<String> =
            raw.split(',', ';', '\n')
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(20)

        fun fromMap(map: Map<*, *>?): AutoSelectConfig {
            if (map == null) return AutoSelectConfig()
            return AutoSelectConfig(
                strategy = AutoSelectStrategy.fromKey(map["strategy"] as? String).key,
                preferFavorites = map["preferFavorites"] as? Boolean ?: false,
                fallbackSortByPing = map["fallbackSortByPing"] as? Boolean ?: false,
                fallbackToleranceMs = ((map["fallbackToleranceMs"] as? Number)?.toInt() ?: 300).coerceIn(50, 5000),
                maxPingMs = ((map["maxPingMs"] as? Number)?.toInt() ?: 0).coerceIn(0, 10000),
                autoProbeOnConnect = map["autoProbeOnConnect"] as? Boolean ?: true,
                interruptConnectionsOnSwitch = map["interruptConnectionsOnSwitch"] as? Boolean ?: false,
                realProxyUrlTest = map["realProxyUrlTest"] as? Boolean ?: true,
                pingTtlSec = ((map["pingTtlSec"] as? Number)?.toInt() ?: DEFAULT_PING_TTL_SEC).coerceIn(0, 86400),
                antiFlapPenalty = map["antiFlapPenalty"] as? Boolean ?: true,
                excludeNoiseNodes = map["excludeNoiseNodes"] as? Boolean ?: true,
                preferredRegions = (map["preferredRegions"] as? String ?: "").take(240),
                excludeNameKeywords = (map["excludeNameKeywords"] as? String ?: "").take(240),
                targetServiceId = (map["targetServiceId"] as? String ?: "").trim().take(80),
                targetServiceUrl = (map["targetServiceUrl"] as? String ?: "").trim().take(320)
            )
        }
    }
}

@Keep
data class TunnelSettings(
    val selectionMode: String = SelectionMode.URLTEST.key,
    val activePreset: String = IncyPreset.BALANCED.key,
    val urlTestEndpoint: String = "https://www.gstatic.com/generate_204",
    val urlTestIntervalSec: Int = 300,
    val urlTestToleranceMs: Int = 50,
    val autoSelectConfig: AutoSelectConfig = AutoSelectConfig(),
    val tlsConfig: TlsTricksConfig = TlsTricksConfig(),
    val warpConfig: WarpConfig = WarpConfig(),
    val routingFlags: RoutingFlags = RoutingFlags(),
    val splitTunnelMode: String = SplitTunnelMode.ALL.key,
    val splitTunnelPackages: List<String> = emptyList(),
    val dnsRemote: String = "https://1.1.1.1/dns-query",
    val dnsDirect: String = "https://dns.google/dns-query",
    val fakeIp: Boolean = true,
    val tunStack: String = TunStack.MIXED.key,
    val mtu: Int = 1400,
    val ipv6Mode: String = Ipv6Mode.PREFER_IPV4.key
) {
    val selectionModeEnum: SelectionMode get() = SelectionMode.fromKey(selectionMode)
    val presetEnum: IncyPreset get() = IncyPreset.fromKey(activePreset)
    val splitModeEnum: SplitTunnelMode get() = SplitTunnelMode.fromKey(splitTunnelMode)
    val tunStackEnum: TunStack get() = TunStack.fromKey(tunStack)
    val ipv6ModeEnum: Ipv6Mode get() = Ipv6Mode.fromKey(ipv6Mode)

    fun applyPreset(preset: IncyPreset): TunnelSettings = when (preset) {
        IncyPreset.BALANCED -> copy(
            activePreset = preset.key,
            tlsConfig = tlsConfig.copy(
                fragmentEnabled = false,
                recordFragmentEnabled = false,
                mixedCaseSni = false,
                paddingEnabled = false,
                utlsFingerprint = "chrome"
            ),
            warpConfig = warpConfig.copy(enabled = false),
            routingFlags = routingFlags.copy(
                bypassLan = true,
                bypassRegion = true,
                blockAds = true,
                blockQuic = false,
                globalProxy = false
            )
        )
        IncyPreset.ANTI_DPI -> copy(
            activePreset = preset.key,
            tlsConfig = tlsConfig.copy(
                fragmentEnabled = true,
                fragmentPackets = "tlshello",
                fragmentLength = "10-30",
                fragmentInterval = "10-20",
                recordFragmentEnabled = true,
                mixedCaseSni = true,
                paddingEnabled = true,
                paddingSize = "100-220",
                utlsFingerprint = "randomized"
            ),
            routingFlags = routingFlags.copy(
                bypassLan = true,
                blockAds = true,
                blockQuic = true
            )
        )
        IncyPreset.WARP_CHAIN -> copy(
            activePreset = preset.key,
            tlsConfig = tlsConfig.copy(
                fragmentEnabled = true,
                fragmentPackets = "tlshello",
                mixedCaseSni = true
            ),
            warpConfig = warpConfig.copy(
                enabled = true,
                mode = WarpMode.PROXY_TO_WARP.key,
                noiseEnabled = true,
                noiseMode = "m4",
                noiseCount = "5-10",
                noiseSize = "10-30",
                noiseDelay = "10-20"
            ),
            routingFlags = routingFlags.copy(
                bypassLan = true,
                blockAds = true
            )
        )
        IncyPreset.REGIONAL -> copy(
            activePreset = preset.key,
            routingFlags = routingFlags.copy(
                bypassLan = true,
                bypassRegion = true,
                blockAds = true,
                globalProxy = false
            )
        )
        IncyPreset.GLOBAL -> copy(
            activePreset = preset.key,
            routingFlags = routingFlags.copy(
                bypassLan = true,
                bypassRegion = false,
                blockAds = false,
                globalProxy = true
            )
        )
        IncyPreset.CUSTOM -> copy(activePreset = preset.key)
    }

    fun applyAutoSelectStrategy(strategy: AutoSelectStrategy): TunnelSettings = when (strategy) {
        AutoSelectStrategy.HIDDIFY -> copy(
            urlTestEndpoint = AutoSelectConfig.HIDDIFY_DEFAULT_ENDPOINT,
            urlTestIntervalSec = 300,
            urlTestToleranceMs = 50,
            autoSelectConfig = autoSelectConfig.copy(
                strategy = AutoSelectStrategy.HIDDIFY.key,
                fallbackToleranceMs = 300,
                pingTtlSec = AutoSelectConfig.DEFAULT_PING_TTL_SEC,
                fallbackSortByPing = false,
                autoProbeOnConnect = true,
                realProxyUrlTest = true,
                antiFlapPenalty = true,
                excludeNoiseNodes = true,
                interruptConnectionsOnSwitch = false
            )
        )
        AutoSelectStrategy.MAX_SPEED -> copy(
            urlTestEndpoint = AutoSelectConfig.HIDDIFY_DEFAULT_ENDPOINT,
            urlTestIntervalSec = 120,
            urlTestToleranceMs = 15,
            autoSelectConfig = autoSelectConfig.copy(
                strategy = AutoSelectStrategy.MAX_SPEED.key,
                fallbackToleranceMs = 100,
                pingTtlSec = 120,
                fallbackSortByPing = true,
                autoProbeOnConnect = true,
                realProxyUrlTest = true,
                antiFlapPenalty = true,
                excludeNoiseNodes = true,
                interruptConnectionsOnSwitch = false
            )
        )
        AutoSelectStrategy.FEWER_SWITCHES -> copy(
            urlTestEndpoint = AutoSelectConfig.HIDDIFY_DEFAULT_ENDPOINT,
            urlTestIntervalSec = 600,
            urlTestToleranceMs = 250,
            autoSelectConfig = autoSelectConfig.copy(
                strategy = AutoSelectStrategy.FEWER_SWITCHES.key,
                fallbackToleranceMs = 600,
                pingTtlSec = 900,
                fallbackSortByPing = false,
                autoProbeOnConnect = true,
                realProxyUrlTest = true,
                antiFlapPenalty = true,
                excludeNoiseNodes = true,
                interruptConnectionsOnSwitch = false
            )
        )
        AutoSelectStrategy.CUSTOM -> copy(
            autoSelectConfig = autoSelectConfig.copy(strategy = AutoSelectStrategy.CUSTOM.key)
        )
    }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "selectionMode" to SelectionMode.fromKey(selectionMode).key,
        "activePreset" to IncyPreset.fromKey(activePreset).key,
        "urlTestEndpoint" to urlTestEndpoint.trim()
            .let { if (it.length >= 8) it else "https://www.gstatic.com/generate_204" }
            .take(512),
        "urlTestIntervalSec" to urlTestIntervalSec.coerceIn(30, 86400),
        "urlTestToleranceMs" to urlTestToleranceMs.coerceIn(10, 5000),
        "autoSelectConfig" to autoSelectConfig.toMap(),
        "tlsConfig" to tlsConfig.toMap(),
        "warpConfig" to warpConfig.toMap(),
        "routingFlags" to routingFlags.toMap(),
        "splitTunnelMode" to SplitTunnelMode.fromKey(splitTunnelMode).key,
        "splitTunnelPackages" to splitTunnelPackages.distinct().filter { it.isNotBlank() }.take(300),
        "dnsRemote" to dnsRemote.trim()
            .let { if (it.length >= 3) it else "https://1.1.1.1/dns-query" }
            .take(255),
        "dnsDirect" to dnsDirect.trim()
            .let { if (it.length >= 3) it else "https://dns.google/dns-query" }
            .take(255),
        "fakeIp" to fakeIp,
        "tunStack" to TunStack.fromKey(tunStack).key,
        "mtu" to mtu.coerceIn(1200, 9000),
        "ipv6Mode" to Ipv6Mode.fromKey(ipv6Mode).key,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = toCreateMap().filterKeys { it != "createdAt" }

    companion object {
        fun fromSnapshot(doc: DocumentSnapshot): TunnelSettings {
            val data = doc.data ?: return TunnelSettings()
            val pkgs = (data["splitTunnelPackages"] as? List<*>)
                ?.mapNotNull { it as? String }
                ?.take(300)
                ?: emptyList()
            return TunnelSettings(
                selectionMode = data["selectionMode"] as? String ?: SelectionMode.URLTEST.key,
                activePreset = data["activePreset"] as? String ?: IncyPreset.BALANCED.key,
                urlTestEndpoint = data["urlTestEndpoint"] as? String ?: "https://www.gstatic.com/generate_204",
                urlTestIntervalSec = (data["urlTestIntervalSec"] as? Number)?.toInt() ?: 300,
                urlTestToleranceMs = (data["urlTestToleranceMs"] as? Number)?.toInt() ?: 50,
                autoSelectConfig = AutoSelectConfig.fromMap(data["autoSelectConfig"] as? Map<*, *>),
                tlsConfig = TlsTricksConfig.fromMap(data["tlsConfig"] as? Map<*, *>),
                warpConfig = WarpConfig.fromMap(data["warpConfig"] as? Map<*, *>),
                routingFlags = RoutingFlags.fromMap(data["routingFlags"] as? Map<*, *>),
                splitTunnelMode = data["splitTunnelMode"] as? String ?: SplitTunnelMode.ALL.key,
                splitTunnelPackages = pkgs,
                dnsRemote = data["dnsRemote"] as? String ?: "https://1.1.1.1/dns-query",
                dnsDirect = data["dnsDirect"] as? String ?: "https://dns.google/dns-query",
                fakeIp = data["fakeIp"] as? Boolean ?: true,
                tunStack = data["tunStack"] as? String ?: TunStack.MIXED.key,
                mtu = (data["mtu"] as? Number)?.toInt() ?: 1400,
                ipv6Mode = data["ipv6Mode"] as? String ?: Ipv6Mode.PREFER_IPV4.key
            )
        }
    }
}

enum class LogLevel(val tag: String) {
    DEBUG("DEBUG"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR")
}

data class LogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val source: String,
    val message: String
)

enum class ConnectionState {
    DISCONNECTED,
    TESTING,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class CoreEngineStatus {
    NATIVE_LIBBOX,
    CONTROL_PLANE_ONLY
}

data class TrafficSnapshot(
    val rxBytesTotal: Long = 0L,
    val txBytesTotal: Long = 0L,
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val connectedSinceMs: Long = 0L,
    val rxHistory: List<Long> = List(24) { 0L },
    val txHistory: List<Long> = List(24) { 0L }
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystem: Boolean = false,
    val uid: Int = 0
)

data class WarpEndpointResult(
    val endpoint: String,
    val pingMs: Int
)
