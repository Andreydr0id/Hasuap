package com.example.core

import com.example.model.AutoSelectStrategy
import com.example.model.Ipv6Mode
import com.example.model.ProtocolType
import com.example.model.RoutingRule
import com.example.model.RuleAction
import com.example.model.RuleMatchType
import com.example.model.SecurityMode
import com.example.model.SelectionMode
import com.example.model.SplitTunnelMode
import com.example.model.TlsTricksConfig
import com.example.model.TransportType
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpMode
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI

data class CompiledSingBoxResult(
    val json: String,
    val outboundCount: Int,
    val routeRuleCount: Int,
    val lineCount: Int,
    val warnings: List<String>,
    val profileIdByTag: Map<String, String> = emptyMap()
)

data class CompiledSingBoxProbeBatch(
    val json: String,
    val portByProfileId: Map<String, Int>,
    val ports: List<Int>,
    val skippedIds: List<String>
)

/**
 * Compiles Hasuap models into a strict sing-box 1.12 / 1.13+ configuration JSON compatible with
 * the bundled native `libbox` engine:
 * - Typed DNS transports (`local`, `udp`, `tcp`, `tls`, `https`, `quic`, `fakeip`)
 * - Root `endpoints` for WireGuard and Cloudflare WARP (chaining & direct)
 * - VLESS/XTLS-Reality, VMess, Trojan, Shadowsocks, Hysteria2
 * - Hiddify-style `urltest` / `fallback` / `manual` auto-selection
 * - Upstream TLS ClientHello fragmentation (`tls.fragment`, `tls.record_fragment`), ECH, uTLS, mux/brutal
 * - Rule actions (`sniff`, `hijack-dns`, `reject`), offline regional ccTLD bypass + remote `.srs` sets
 * - Android TUN inbound with per-app split-tunneling
 */
object SingBoxConfigCompiler {

    const val FALLBACK_TOLERANCE_MS = 300
    private val IPV4_REGEX = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")

    fun compile(
        profiles: List<VpnProfile>,
        selectedProfileId: String?,
        settings: TunnelSettings,
        rules: List<RoutingRule>,
        selfPackageName: String = "app.hasuap.com",
        includeRemoteRuleSets: Boolean = false,
        localRuleSetPaths: Map<String, String> = emptyMap(),
        includeTunInbound: Boolean = true,
        includeMixedInbound: Boolean = true,
        mixedListenAddress: String = "127.0.0.1",
        mixedPort: Int = LOCAL_MIXED_PORT,
        overrideTunStack: String? = null,
        xraySocksPortsByProfileId: Map<String, Int> = emptyMap(),
        enableCacheFile: Boolean = true,
        verifiedServiceIds: Set<String>? = null
    ): CompiledSingBoxResult {
        val warnings = mutableListOf<String>()
        val root = JSONObject()

        // 1. Log
        root.put("log", JSONObject().apply {
            put("level", "info")
            put("timestamp", true)
        })

        // 2. Outbounds & Endpoints (WireGuard / WARP live under root `endpoints` in sing-box 1.12/1.13+)
        val endpoints = JSONArray()
        val outbounds = JSONArray()
        val nodeTags = mutableListOf<String>()
        val usedTags = mutableSetOf(
            "proxy", "auto", "fallback", "direct", "block", "dns-out", "warp-out", "warp-inner"
        )

        val warpRequested = settings.warpConfig.enabled
        val warpReady = warpRequested && settings.warpConfig.hasCredentials
        val warpMode = settings.warpConfig.modeEnum
        if (warpRequested && !warpReady) {
            warnings.add("WARP enabled without private key — use Auto-Register or enter key manually.")
        }

        val profileTagById = mutableMapOf<String, String>()
        val compiledOutbounds = mutableListOf<JSONObject>()
        val compiledEndpoints = mutableListOf<JSONObject>()

        profiles.forEachIndexed { idx, profile ->
            if (profile.address.isBlank() || profile.port !in 1..65535) {
                warnings.add("Skipped invalid node '${profile.name}': missing address or port.")
                return@forEachIndexed
            }
            val baseTag = sanitizeTag(profile.name.ifBlank { "${profile.protocol}-${idx + 1}" })
            var uniqueTag = baseTag
            var suffix = 2
            while (!usedTags.add(uniqueTag)) {
                uniqueTag = "${baseTag}_$suffix"
                suffix++
            }
            val detourTag = if (warpReady && warpMode == WarpMode.WARP_TO_PROXY) "warp-out" else null

            val xrayPort = profile.id.takeIf { it.isNotBlank() }?.let { xraySocksPortsByProfileId[it] }
            if (xrayPort != null && xrayPort in 1..65535) {
                nodeTags.add(uniqueTag)
                profileTagById[profile.id] = uniqueTag
                compiledOutbounds.add(JSONObject().apply {
                    put("type", "socks")
                    put("tag", uniqueTag)
                    put("server", "127.0.0.1")
                    put("server_port", xrayPort)
                    put("version", "5")
                })
            } else if (profile.protocolEnum == ProtocolType.WIREGUARD || profile.protocolEnum == ProtocolType.WARP) {
                if (profile.uuid.isBlank() || profile.publicKey.isBlank()) {
                    warnings.add("Skipped WireGuard node '${profile.name}': missing key.")
                    return@forEachIndexed
                }
                nodeTags.add(uniqueTag)
                if (profile.id.isNotBlank()) profileTagById[profile.id] = uniqueTag
                compiledEndpoints.add(buildWireGuardNodeEndpoint(profile, uniqueTag, detourTag))
            } else {
                nodeTags.add(uniqueTag)
                if (profile.id.isNotBlank()) profileTagById[profile.id] = uniqueTag
                compiledOutbounds.add(buildNodeOutbound(profile, uniqueTag, settings.tlsConfig, detourTag))
            }
        }

        if (selectedProfileId != null) {
            val sel = profiles.firstOrNull { it.id == selectedProfileId }
            if (sel != null &&
                XrayConfigCompiler.isXhttpProfile(sel) &&
                sel.id !in xraySocksPortsByProfileId
            ) {
                warnings.add(
                    "Selected server '${sel.name}' uses xHTTP/splithttp; enable Xray-core (Auto or Xray) in Core settings for native xHTTP support."
                )
            }
        }

        val hasNodes = nodeTags.isNotEmpty()
        val hasProxyTarget = hasNodes || warpReady

        val effectiveFakeIp = settings.fakeIp && includeTunInbound
        val effectiveMixedInbound = includeMixedInbound || !includeTunInbound
        val effectiveMixedPort = mixedPort.coerceIn(1024, 65535)
        val effectiveMixedListen = if (mixedListenAddress == "0.0.0.0") "0.0.0.0" else "127.0.0.1"

        // 3. DNS (typed sing-box 1.12 / 1.13+ format; skip FakeIP in Proxy-only mode)
        root.put(
            "dns",
            buildDns(
                settings = settings,
                hasProxyTarget = hasProxyTarget,
                includeRemoteRuleSets = includeRemoteRuleSets,
                localRuleSetPaths = localRuleSetPaths,
                allowFakeIp = effectiveFakeIp
            )
        )

        // 4. Inbounds (Android TUN and/or local mixed HTTP+SOCKS5 proxy)
        root.put(
            "inbounds",
            buildInbounds(
                settings = settings,
                selfPackageName = selfPackageName,
                includeTunInbound = includeTunInbound,
                includeMixedInbound = effectiveMixedInbound,
                mixedListenAddress = effectiveMixedListen,
                mixedPort = effectiveMixedPort,
                overrideTunStack = overrideTunStack
            )
        )

        // 5. Primary Selector ("proxy")
        val selectorMembers = JSONArray()
        if (hasNodes) {
            selectorMembers.put("auto")
            if (settings.selectionModeEnum == SelectionMode.FALLBACK) {
                selectorMembers.put("fallback")
            }
        }
        if (warpReady) {
            selectorMembers.put(if (warpMode == WarpMode.WARP_IN_WARP) "warp-inner" else "warp-out")
        }
        nodeTags.forEach { selectorMembers.put(it) }
        if (selectorMembers.length() == 0) {
            selectorMembers.put("direct")
            warnings.add("No proxy nodes configured; selector falls back to direct.")
        }

        val defaultTag = when {
            warpReady && warpMode == WarpMode.DIRECT -> "warp-out"
            warpReady && warpMode == WarpMode.WARP_IN_WARP -> "warp-inner"
            warpReady && warpMode == WarpMode.PROXY_TO_WARP && hasNodes -> "warp-out"
            settings.selectionModeEnum == SelectionMode.MANUAL && selectedProfileId != null ->
                profileTagById[selectedProfileId] ?: nodeTags.firstOrNull() ?: "direct"
            settings.selectionModeEnum == SelectionMode.FALLBACK && hasNodes -> "fallback"
            hasNodes -> "auto"
            else -> "direct"
        }

        outbounds.put(JSONObject().apply {
            put("type", "selector")
            put("tag", "proxy")
            put("outbounds", selectorMembers)
            put("default", defaultTag)
            put("interrupt_exist_connections", true)
        })

        // Hiddify-style UrlTest Auto-Select ("auto") & Fallback ("fallback")
        if (hasNodes) {
            val rulesCfg = settings.autoSelectConfig
            val validProfiles = profiles.filter { it.id in profileTagById }
            val serviceScoped = if (!verifiedServiceIds.isNullOrEmpty()) {
                validProfiles.filter { it.id in verifiedServiceIds }.ifEmpty { validProfiles }
            } else {
                validProfiles
            }
            val filteredCandidates = LatencyProber.filterAutoCandidates(serviceScoped, rulesCfg)
                .ifEmpty { serviceScoped }

            var autoPool = filteredCandidates
            val nonLowAuto = autoPool.filterNot { it.lowPriority }
            if (nonLowAuto.isNotEmpty()) {
                autoPool = nonLowAuto
            }
            if (rulesCfg.preferFavorites) {
                val liveFavs = autoPool.filter { it.favorite && it.lastPingMs != LatencyProber.PING_TIMEOUT }
                val hasAnyNonFavHealthy = autoPool.any { !it.favorite && it.lastPingMs != LatencyProber.PING_TIMEOUT }
                val favs = when {
                    liveFavs.isNotEmpty() -> liveFavs
                    !hasAnyNonFavHealthy -> autoPool.filter { it.favorite }
                    else -> emptyList()
                }
                if (favs.isNotEmpty()) autoPool = favs
            }
            val prefTokens = rulesCfg.preferredTokens()
            if (prefTokens.isNotEmpty()) {
                val liveRegions = autoPool.filter {
                    LatencyProber.matchesAnyToken(it, prefTokens) && it.lastPingMs != LatencyProber.PING_TIMEOUT
                }
                val hasAnyOtherHealthy = autoPool.any {
                    !LatencyProber.matchesAnyToken(it, prefTokens) && it.lastPingMs != LatencyProber.PING_TIMEOUT
                }
                val regionPool = when {
                    liveRegions.isNotEmpty() -> liveRegions
                    !hasAnyOtherHealthy -> autoPool.filter { LatencyProber.matchesAnyToken(it, prefTokens) }
                    else -> emptyList()
                }
                if (regionPool.isNotEmpty()) autoPool = regionPool
            }

            val strategy = rulesCfg.strategyEnum
            val orderedAutoPool = if (strategy == AutoSelectStrategy.MAX_SPEED) {
                autoPool.sortedWith(
                    compareByDescending<VpnProfile> {
                        HiddifyNodeHealthTracker.effectiveSpeedKbps(it, rulesCfg)
                    }.thenBy {
                        val score = HiddifyNodeHealthTracker.effectiveScoreMs(it, rulesCfg)
                        if (it.lastPingMs in 1..60000) score else 90000
                    }
                )
            } else {
                autoPool
            }
            val autoTags = orderedAutoPool.mapNotNull { profileTagById[it.id] }.ifEmpty { nodeTags }
            val endpointUrl = settings.urlTestEndpoint.ifBlank { "https://www.gstatic.com/generate_204" }
            val intervalStr = "${settings.urlTestIntervalSec.coerceIn(30, 86400)}s"
            val idleTimeoutStr = when (strategy) {
                AutoSelectStrategy.MAX_SPEED -> "15m"
                AutoSelectStrategy.FEWER_SWITCHES -> "60m"
                else -> "30m"
            }
            val effectiveUrlTestTol = when (strategy) {
                AutoSelectStrategy.MAX_SPEED -> minOf(settings.urlTestToleranceMs.coerceIn(10, 5000), 25)
                AutoSelectStrategy.FEWER_SWITCHES -> maxOf(settings.urlTestToleranceMs.coerceIn(10, 5000), 250)
                else -> settings.urlTestToleranceMs.coerceIn(10, 5000)
            }
            val effectiveInterrupt = if (strategy == AutoSelectStrategy.FEWER_SWITCHES) {
                false
            } else {
                rulesCfg.interruptConnectionsOnSwitch
            }

            outbounds.put(JSONObject().apply {
                put("type", "urltest")
                put("tag", "auto")
                put("outbounds", JSONArray(autoTags))
                put("url", endpointUrl)
                put("interval", intervalStr)
                put("tolerance", effectiveUrlTestTol)
                put("idle_timeout", idleTimeoutStr)
                put("interrupt_exist_connections", effectiveInterrupt)
            })

            if (settings.selectionModeEnum == SelectionMode.FALLBACK) {
                val prioritized = LatencyProber.prioritizeAutoCandidates(filteredCandidates, rulesCfg)
                val sortFallbackByPing = rulesCfg.fallbackSortByPing || strategy == AutoSelectStrategy.MAX_SPEED
                val orderedFallback = if (sortFallbackByPing) {
                    prioritized.sortedWith(
                        compareBy<VpnProfile>(
                            { p ->
                                when {
                                    p.lowPriority -> 2
                                    rulesCfg.preferFavorites && p.favorite -> 0
                                    else -> 1
                                }
                            },
                            { p -> if (prefTokens.isNotEmpty() && LatencyProber.matchesAnyToken(p, prefTokens)) 0 else 1 },
                            { p ->
                                if (strategy == AutoSelectStrategy.MAX_SPEED) {
                                    -HiddifyNodeHealthTracker.effectiveSpeedKbps(p, rulesCfg)
                                } else {
                                    0
                                }
                            },
                            { p ->
                                val score = HiddifyNodeHealthTracker.effectiveScoreMs(p, rulesCfg)
                                when {
                                    p.lastPingMs in 1..60000 -> score
                                    p.lastPingMs == -1 -> 90000
                                    else -> 99999
                                }
                            }
                        )
                    )
                } else {
                    prioritized
                }
                val effectiveFallbackTol = when (strategy) {
                    AutoSelectStrategy.MAX_SPEED -> minOf(rulesCfg.fallbackToleranceMs.coerceIn(50, 5000), 120)
                    AutoSelectStrategy.FEWER_SWITCHES -> maxOf(rulesCfg.fallbackToleranceMs.coerceIn(50, 5000), 500)
                    else -> rulesCfg.fallbackToleranceMs.coerceIn(50, 5000)
                }
                val orderedTags = orderedFallback
                    .mapNotNull { profileTagById[it.id] }
                    .ifEmpty { nodeTags }
                outbounds.put(JSONObject().apply {
                    put("type", "urltest")
                    put("tag", "fallback")
                    put("outbounds", JSONArray(orderedTags))
                    put("url", endpointUrl)
                    put("interval", intervalStr)
                    put("tolerance", effectiveFallbackTol)
                    put("idle_timeout", idleTimeoutStr)
                    put("interrupt_exist_connections", effectiveInterrupt)
                })
            }
        }

        // WARP WireGuard endpoints (only emit when credentials exist so libbox checkConfig succeeds)
        if (warpReady) {
            val selectedTargetTag = when {
                !hasNodes -> null
                settings.selectionModeEnum == SelectionMode.MANUAL && selectedProfileId != null ->
                    profileTagById[selectedProfileId] ?: nodeTags.firstOrNull()
                settings.selectionModeEnum == SelectionMode.FALLBACK -> "fallback"
                else -> "auto"
            }
            val warpDetour = when (warpMode) {
                WarpMode.PROXY_TO_WARP -> selectedTargetTag
                else -> null
            }
            endpoints.put(buildWarpEndpoint(settings, "warp-out", warpDetour))
            if (warpMode == WarpMode.WARP_IN_WARP) {
                endpoints.put(buildWarpEndpoint(settings, "warp-inner", "warp-out"))
            }
        }
        compiledEndpoints.forEach { endpoints.put(it) }
        if (endpoints.length() > 0) {
            root.put("endpoints", endpoints)
        }

        compiledOutbounds.forEach { outbounds.put(it) }

        // Direct outbound (note: `block` outbound was deprecated/removed in sing-box 1.13;
        // route rules use `"action": "reject"` instead).
        outbounds.put(JSONObject().apply {
            put("type", "direct")
            put("tag", "direct")
        })

        root.put("outbounds", outbounds)

        // 6. Route
        val (routeObj, ruleCount) = buildRoute(
            settings = settings,
            customRules = rules,
            hasProxyTarget = hasProxyTarget,
            includeRemoteRuleSets = includeRemoteRuleSets,
            localRuleSetPaths = localRuleSetPaths
        )
        root.put("route", routeObj)

        // 7. Experimental (cache_file inside Libbox workingPath; disabled on safe fallback configs)
        root.put("experimental", JSONObject().apply {
            put("cache_file", JSONObject().apply {
                put("enabled", enableCacheFile)
                if (enableCacheFile) {
                    put("store_fakeip", effectiveFakeIp)
                }
            })
        })

        val formatted = root.toString(2)
        val idByTag = profileTagById.entries.associate { (id, tag) -> tag to id }
        return CompiledSingBoxResult(
            json = formatted,
            outboundCount = outbounds.length() + endpoints.length(),
            routeRuleCount = ruleCount,
            lineCount = formatted.count { it == '\n' } + 1,
            warnings = warnings,
            profileIdByTag = idByTag
        )
    }

    fun compileSingleNodeJson(profile: VpnProfile, tlsTricks: TlsTricksConfig): String {
        val tag = sanitizeTag(profile.name.ifBlank { profile.address })
        val obj = if (profile.protocolEnum == ProtocolType.WIREGUARD || profile.protocolEnum == ProtocolType.WARP) {
            buildWireGuardNodeEndpoint(profile, tag, null)
        } else {
            buildNodeOutbound(profile, tag, tlsTricks, null)
        }
        return obj.toString(2)
    }

    /**
     * Compiles a minimal headless sing-box 1.12/1.13+ configuration with one loopback `mixed`
     * inbound per valid [VpnProfile], routed 1-to-1 to its outbound or WireGuard endpoint.
     * `cache_file` is disabled so it never contends with the active VPN tunnel's BoltDB cache.
     */
    fun compileProbeBatch(
        profiles: List<VpnProfile>,
        tlsConfig: TlsTricksConfig,
        dnsRemote: String = "https://1.1.1.1/dns-query"
    ): CompiledSingBoxProbeBatch? {
        val validProfiles = mutableListOf<VpnProfile>()
        val skippedIds = mutableListOf<String>()
        val seenIds = mutableSetOf<String>()
        profiles.forEach { p ->
            if (p.id.isNotBlank() && !seenIds.add(p.id)) return@forEach
            val isWg = p.protocolEnum == ProtocolType.WIREGUARD || p.protocolEnum == ProtocolType.WARP
            val ok = p.id.isNotBlank() &&
                p.address.isNotBlank() &&
                p.port in 1..65535 &&
                (!isWg || (p.uuid.isNotBlank() && p.publicKey.isNotBlank()))
            if (ok) validProfiles.add(p) else if (p.id.isNotBlank()) skippedIds.add(p.id)
        }
        if (validProfiles.isEmpty()) return null

        val ports = XrayConfigCompiler.allocateLoopbackPorts(validProfiles.size)
        if (ports.size != validProfiles.size) return null

        val inbounds = JSONArray()
        val outbounds = JSONArray()
        val endpoints = JSONArray()
        val routeRules = JSONArray()
        val dnsServers = JSONArray().apply {
            put(JSONObject().apply {
                put("type", "local")
                put("tag", "dns-local")
            })
        }
        val dnsRules = JSONArray()
        val portById = linkedMapOf<String, Int>()
        val remoteDnsAddr = dnsRemote.ifBlank { "https://1.1.1.1/dns-query" }

        validProfiles.forEachIndexed { idx, profile ->
            val port = ports[idx]
            val inTag = "probe-in-$idx"
            val nodeTag = "probe-node-$idx"
            portById[profile.id] = port

            inbounds.put(JSONObject().apply {
                put("type", "mixed")
                put("tag", inTag)
                put("listen", "127.0.0.1")
                put("listen_port", port)
            })

            val isWg = profile.protocolEnum == ProtocolType.WIREGUARD || profile.protocolEnum == ProtocolType.WARP
            if (isWg) {
                endpoints.put(buildWireGuardNodeEndpoint(profile, nodeTag, null))
                val dnsTag = "dns-wg-$idx"
                dnsServers.put(buildTypedDnsServer(dnsTag, remoteDnsAddr, nodeTag))
                dnsRules.put(JSONObject().apply {
                    put("inbound", JSONArray().put(inTag))
                    put("server", dnsTag)
                })
            } else {
                outbounds.put(buildNodeOutbound(profile, nodeTag, tlsConfig, null))
            }

            routeRules.put(JSONObject().apply {
                put("inbound", JSONArray().put(inTag))
                put("outbound", nodeTag)
            })
        }

        outbounds.put(JSONObject().apply {
            put("type", "direct")
            put("tag", "direct")
        })

        val root = JSONObject().apply {
            put("log", JSONObject().apply {
                put("level", "error")
            })
            put("dns", JSONObject().apply {
                put("servers", dnsServers)
                if (dnsRules.length() > 0) put("rules", dnsRules)
                put("final", "dns-local")
                put("strategy", "prefer_ipv4")
                put("independent_cache", true)
            })
            put("inbounds", inbounds)
            if (endpoints.length() > 0) put("endpoints", endpoints)
            put("outbounds", outbounds)
            put("route", JSONObject().apply {
                put("auto_detect_interface", true)
                put("default_domain_resolver", "dns-local")
                put("rules", routeRules)
                put("final", "direct")
            })
            put("experimental", JSONObject().apply {
                put("cache_file", JSONObject().apply {
                    put("enabled", false)
                })
            })
        }

        return CompiledSingBoxProbeBatch(
            json = root.toString(2),
            portByProfileId = portById,
            ports = ports,
            skippedIds = skippedIds
        )
    }

    private fun buildDns(
        settings: TunnelSettings,
        hasProxyTarget: Boolean,
        includeRemoteRuleSets: Boolean,
        localRuleSetPaths: Map<String, String>,
        allowFakeIp: Boolean
    ): JSONObject {
        val ipv6Enabled = settings.ipv6ModeEnum != Ipv6Mode.DISABLE &&
            settings.ipv6ModeEnum != Ipv6Mode.IPV4_ONLY

        val servers = JSONArray().apply {
            // System DNS bound to underlying physical network via AndroidPlatformInterface.localDNSTransport()
            put(JSONObject().apply {
                put("type", "local")
                put("tag", "dns-local")
            })
            // Remote DNS routed via proxy (when proxy/WARP exists)
            put(
                buildTypedDnsServer(
                    tag = "dns-remote",
                    rawAddress = settings.dnsRemote.ifBlank { "https://1.1.1.1/dns-query" },
                    detour = if (hasProxyTarget) "proxy" else null
                )
            )
            // Direct DNS without empty direct detour (sing-box 1.12/1.13 forbids detour="direct" when direct is empty)
            put(
                buildTypedDnsServer(
                    tag = "dns-direct",
                    rawAddress = settings.dnsDirect.ifBlank { "udp://1.1.1.1:53" },
                    detour = null
                )
            )
            if (allowFakeIp) {
                put(JSONObject().apply {
                    put("type", "fakeip")
                    put("tag", "dns-fakeip")
                    put("inet4_range", "198.18.0.0/15")
                    if (ipv6Enabled) {
                        put("inet6_range", "fc00::/18")
                    }
                })
            }
        }

        val dnsRules = JSONArray().apply {
            if (settings.routingFlags.bypassRegion && !settings.routingFlags.globalProxy) {
                val suffixes = regionDomainSuffixes(settings.routingFlags.regionCode)
                if (suffixes.isNotEmpty()) {
                    put(JSONObject().apply {
                        put("domain_suffix", JSONArray(suffixes))
                        put("server", "dns-direct")
                    })
                }
                val code = normalizeRegionCode(settings.routingFlags.regionCode)
                val geositeTag = "geosite-$code"
                val hasGeositeRuleSet = code in SUPPORTED_GEOSITE_REGIONS &&
                    (includeRemoteRuleSets || !localRuleSetPaths[geositeTag].isNullOrBlank())
                if (hasGeositeRuleSet) {
                    put(JSONObject().apply {
                        put("rule_set", geositeTag)
                        put("server", "dns-direct")
                    })
                }
            }
            if (allowFakeIp) {
                put(JSONObject().apply {
                    put("query_type", JSONArray().put("A").put("AAAA"))
                    put("server", "dns-fakeip")
                })
            }
        }

        return JSONObject().apply {
            put("servers", servers)
            put("rules", dnsRules)
            put("final", if (hasProxyTarget) "dns-remote" else "dns-local")
            put("strategy", when (settings.ipv6ModeEnum) {
                Ipv6Mode.DISABLE, Ipv6Mode.IPV4_ONLY -> "ipv4_only"
                Ipv6Mode.PREFER_IPV6 -> "prefer_ipv6"
                Ipv6Mode.PREFER_IPV4 -> "prefer_ipv4"
            })
            put("independent_cache", true)
        }
    }

    /**
     * Converts shorthand DNS address strings (e.g. `https://1.1.1.1/dns-query`, `tls://dns.google`,
     * `udp://8.8.8.8:53`, `1.1.1.1`, `local`) into strict sing-box 1.12 / 1.13 typed DNS server JSON.
     */
    private fun buildTypedDnsServer(tag: String, rawAddress: String, detour: String?): JSONObject {
        val trimmed = rawAddress.trim()
        if (trimmed.equals("local", ignoreCase = true) || trimmed.isBlank()) {
            return JSONObject().apply {
                put("type", "local")
                put("tag", tag)
            }
        }

        val parsed = runCatching {
            val withScheme = if (trimmed.contains("://")) trimmed else "udp://$trimmed"
            URI(withScheme)
        }.getOrNull()

        val scheme = parsed?.scheme?.lowercase().orEmpty()
        val host = parsed?.host?.trim('[', ']')?.takeIf { it.isNotBlank() } ?: "1.1.1.1"
        val port = parsed?.port?.takeIf { it in 1..65535 }
        val path = parsed?.rawPath?.takeIf { it.isNotBlank() }

        val type = when (scheme) {
            "https", "h3" -> if (scheme == "h3") "h3" else "https"
            "tls" -> "tls"
            "quic" -> "quic"
            "tcp" -> "tcp"
            else -> "udp"
        }

        return JSONObject().apply {
            put("type", type)
            put("tag", tag)
            put("server", host)
            if (port != null) {
                put("server_port", port)
            }
            if ((type == "https" || type == "h3") && path != null && path != "/dns-query") {
                put("path", path)
            }
            if (!isIpLiteral(host)) {
                put("domain_resolver", "dns-local")
            }
            if (!detour.isNullOrBlank() && detour != "direct") {
                put("detour", detour)
            }
        }
    }

    private fun buildInbounds(
        settings: TunnelSettings,
        selfPackageName: String,
        includeTunInbound: Boolean,
        includeMixedInbound: Boolean,
        mixedListenAddress: String,
        mixedPort: Int,
        overrideTunStack: String?
    ): JSONArray {
        val result = JSONArray()
        if (includeTunInbound) {
            val addresses = JSONArray().put("172.19.0.1/30")
            if (settings.ipv6ModeEnum != Ipv6Mode.DISABLE && settings.ipv6ModeEnum != Ipv6Mode.IPV4_ONLY) {
                addresses.put("fdfe:dcba:9876::1/126")
            }
            val effectiveStack = overrideTunStack?.takeIf { it.isNotBlank() }
                ?: settings.tunStack.ifBlank { "mixed" }
            val tun = JSONObject().apply {
                put("type", "tun")
                put("tag", "tun-in")
                put("address", addresses)
                put("mtu", settings.mtu.coerceIn(1200, 9000))
                put("auto_route", true)
                put("strict_route", true)
                put("stack", effectiveStack)
                when (settings.splitModeEnum) {
                    SplitTunnelMode.BYPASS -> {
                        val excluded = (settings.splitTunnelPackages + selfPackageName).distinct()
                        put("exclude_package", JSONArray(excluded))
                    }
                    SplitTunnelMode.ONLY -> {
                        val included = settings.splitTunnelPackages.filter { it != selfPackageName }.distinct()
                        if (included.isNotEmpty()) {
                            put("include_package", JSONArray(included))
                        } else {
                            put("exclude_package", JSONArray().put(selfPackageName))
                        }
                    }
                    SplitTunnelMode.ALL -> {
                        put("exclude_package", JSONArray().put(selfPackageName))
                    }
                }
            }
            result.put(tun)
        }
        if (includeMixedInbound || !includeTunInbound) {
            result.put(JSONObject().apply {
                put("type", "mixed")
                put("tag", "mixed-in")
                put("listen", mixedListenAddress)
                put("listen_port", mixedPort)
            })
        }
        return result
    }

    private fun buildNodeOutbound(
        profile: VpnProfile,
        tag: String,
        tlsTricks: TlsTricksConfig,
        detour: String?
    ): JSONObject {
        val obj = JSONObject()
        obj.put("tag", tag)
        obj.put("server", profile.address.trim())
        obj.put("server_port", profile.port)
        if (!detour.isNullOrBlank()) obj.put("detour", detour)

        when (profile.protocolEnum) {
            ProtocolType.VLESS -> {
                obj.put("type", "vless")
                obj.put("uuid", profile.uuid.trim())
                if (profile.flow.isNotBlank()) obj.put("flow", profile.flow.trim())
                val pe = profile.extraParams?.get("packetEncoding")?.trim().orEmpty().ifBlank { "xudp" }
                obj.put("packet_encoding", pe)
            }
            ProtocolType.VMESS -> {
                obj.put("type", "vmess")
                obj.put("uuid", profile.uuid.trim())
                obj.put("security", profile.extraParams?.get("scy")?.ifBlank { "auto" } ?: "auto")
                obj.put("alter_id", profile.extraParams?.get("aid")?.toIntOrNull() ?: 0)
            }
            ProtocolType.TROJAN -> {
                obj.put("type", "trojan")
                obj.put("password", profile.uuid)
            }
            ProtocolType.SHADOWSOCKS -> {
                obj.put("type", "shadowsocks")
                obj.put("method", profile.extraParams?.get("method")?.ifBlank { "aes-256-gcm" } ?: "aes-256-gcm")
                obj.put("password", profile.uuid)
            }
            ProtocolType.HYSTERIA2 -> {
                obj.put("type", "hysteria2")
                obj.put("password", profile.uuid)
                profile.extraParams?.get("obfs")?.takeIf { it.isNotBlank() }?.let { obfsType ->
                    obj.put("obfs", JSONObject().apply {
                        put("type", obfsType)
                        put("password", profile.extraParams["obfsPassword"].orEmpty())
                    })
                }
            }
            ProtocolType.WIREGUARD, ProtocolType.WARP -> {
                // WireGuard/WARP profiles are routed through buildWireGuardNodeEndpoint()
                obj.put("type", "direct")
                return obj
            }
        }

        // TLS / Reality + upstream sing-box 1.12/1.13 TLS fragmentation tricks
        val requiresTls = profile.securityEnum != SecurityMode.NONE ||
            profile.protocolEnum == ProtocolType.HYSTERIA2
        if (requiresTls && profile.protocolEnum != ProtocolType.SHADOWSOCKS) {
            val tls = JSONObject().apply {
                put("enabled", true)
                val effectiveSni = profile.sni.trim().ifBlank { profile.address.trim() }
                if (effectiveSni.isNotBlank()) {
                    put("server_name", effectiveSni)
                }
                if (profile.allowInsecure || tlsTricks.allowInsecure) {
                    put("insecure", true)
                }

                val alpnSource = profile.alpn.ifBlank {
                    if (profile.protocolEnum == ProtocolType.HYSTERIA2) "h3" else tlsTricks.alpn
                }
                val alpnList = alpnSource.split(",").map { it.trim() }.filter { it.isNotBlank() }
                if (alpnList.isNotEmpty() && profile.securityEnum != SecurityMode.REALITY) {
                    put("alpn", JSONArray(alpnList))
                }

                val fp = profile.fingerprint.trim().ifBlank { tlsTricks.utlsFingerprint.trim() }
                if (fp.isNotBlank() && profile.protocolEnum != ProtocolType.HYSTERIA2) {
                    put("utls", JSONObject().apply {
                        put("enabled", true)
                        put("fingerprint", fp)
                    })
                }

                if (profile.securityEnum == SecurityMode.REALITY) {
                    put("reality", JSONObject().apply {
                        put("enabled", true)
                        put("public_key", profile.publicKey.trim())
                        if (profile.shortId.isNotBlank()) {
                            put("short_id", profile.shortId.trim())
                        }
                    })
                }

                if (tlsTricks.echEnabled && profile.securityEnum != SecurityMode.REALITY) {
                    put("ech", JSONObject().apply {
                        put("enabled", true)
                        if (tlsTricks.echConfig.isNotBlank()) {
                            put("config", JSONArray().put(tlsTricks.echConfig.trim()))
                        }
                    })
                }

                // Native sing-box 1.12/1.13 TCP ClientHello fragmentation
                if (tlsTricks.fragmentEnabled && profile.protocolEnum != ProtocolType.HYSTERIA2) {
                    put("fragment", true)
                    put("fragment_fallback_delay", "500ms")
                }

                // Native sing-box 1.12/1.13 TLS record fragmentation
                if (tlsTricks.recordFragmentEnabled && profile.protocolEnum != ProtocolType.HYSTERIA2) {
                    put("record_fragment", true)
                }
            }
            obj.put("tls", tls)
        }

        // Transport
        when (profile.transportEnum) {
            TransportType.WS -> obj.put("transport", JSONObject().apply {
                put("type", "ws")
                put("path", profile.transportPath.ifBlank { "/" })
                if (profile.transportHost.isNotBlank()) {
                    put("headers", JSONObject().put("Host", profile.transportHost.trim()))
                }
            })
            TransportType.GRPC -> obj.put("transport", JSONObject().apply {
                put("type", "grpc")
                put("service_name", profile.serviceName.ifBlank { "grpc" })
            })
            TransportType.HTTPUPGRADE -> obj.put("transport", JSONObject().apply {
                put("type", "httpupgrade")
                put("path", profile.transportPath.ifBlank { "/" })
                if (profile.transportHost.isNotBlank()) put("host", profile.transportHost.trim())
            })
            TransportType.H2, TransportType.XHTTP -> obj.put("transport", JSONObject().apply {
                put("type", "http")
                put("path", profile.transportPath.ifBlank { "/" })
                if (profile.transportHost.isNotBlank()) {
                    put("host", JSONArray().put(profile.transportHost.trim()))
                }
            })
            else -> Unit
        }

        // Multiplex (skipped for xtls-rprx-vision & QUIC/Hysteria2 which forbid mux)
        if (tlsTricks.muxEnabled &&
            !profile.flow.contains("vision", true) &&
            profile.protocolEnum != ProtocolType.HYSTERIA2
        ) {
            obj.put("multiplex", JSONObject().apply {
                put("enabled", true)
                put("protocol", tlsTricks.muxProtocol.ifBlank { "h2mux" })
                put("max_streams", tlsTricks.muxMaxStreams.coerceIn(1, 64))
                put("padding", tlsTricks.muxPadding)
                if (tlsTricks.brutalEnabled) {
                    put("brutal", JSONObject().apply {
                        put("enabled", true)
                        put("up_mbps", tlsTricks.brutalUpMbps.coerceAtLeast(1))
                        put("down_mbps", tlsTricks.brutalDownMbps.coerceAtLeast(1))
                    })
                }
            })
        }

        return obj
    }

    private fun buildWireGuardNodeEndpoint(
        profile: VpnProfile,
        tag: String,
        detour: String?
    ): JSONObject {
        val rawAddrs = (profile.extraParams?.get("localAddress") ?: "172.16.0.2/32")
            .split(",")
            .map { ensureCidr(it.trim()) }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf("172.16.0.2/32") }

        val peer = JSONObject().apply {
            put("address", profile.address.trim())
            put("port", profile.port.takeIf { it in 1..65535 } ?: 2408)
            put("public_key", profile.publicKey.trim())
            put("allowed_ips", JSONArray().put("0.0.0.0/0").put("::/0"))
            profile.extraParams?.get("reserved")?.let { res ->
                val bytes = res.split(",").mapNotNull { it.trim().toIntOrNull()?.coerceIn(0, 255) }.take(3)
                if (bytes.size == 3 && bytes.any { it != 0 }) {
                    put("reserved", JSONArray(bytes))
                }
            }
            put("persistent_keepalive_interval", 25)
        }

        return JSONObject().apply {
            put("type", "wireguard")
            put("tag", tag)
            put("system", false)
            put("address", JSONArray(rawAddrs))
            put("private_key", profile.uuid.trim())
            put("mtu", (profile.extraParams?.get("mtu")?.toIntOrNull() ?: 1280).coerceIn(1200, 1500))
            put("peers", JSONArray().put(peer))
            if (!detour.isNullOrBlank()) put("detour", detour)
        }
    }

    private fun buildWarpEndpoint(
        settings: TunnelSettings,
        tag: String,
        detour: String?
    ): JSONObject {
        val warp = settings.warpConfig
        val (host, port) = splitEndpoint(warp.endpoint)
        val localAddresses = JSONArray().apply {
            if (warp.ipv4.isNotBlank()) put(ensureCidr(warp.ipv4))
            if (warp.ipv6.isNotBlank() &&
                settings.ipv6ModeEnum != Ipv6Mode.DISABLE &&
                settings.ipv6ModeEnum != Ipv6Mode.IPV4_ONLY
            ) {
                put(ensureCidr(warp.ipv6))
            }
            if (length() == 0) put("172.16.0.2/32")
        }
        val reservedBytes = warp.reservedBytesList()
        val peer = JSONObject().apply {
            put("address", host)
            put("port", port)
            put("public_key", warp.peerPublicKey.trim())
            put("allowed_ips", JSONArray().put("0.0.0.0/0").put("::/0"))
            if (reservedBytes.size == 3 && reservedBytes.any { it != 0 }) {
                put("reserved", JSONArray(reservedBytes))
            }
            put("persistent_keepalive_interval", 25)
        }
        return JSONObject().apply {
            put("type", "wireguard")
            put("tag", tag)
            put("system", false)
            put("mtu", warp.mtu.coerceIn(1200, 1500))
            put("address", localAddresses)
            put("private_key", warp.privateKey.trim())
            put("peers", JSONArray().put(peer))
            if (!detour.isNullOrBlank()) put("detour", detour)
        }
    }

    private fun buildRoute(
        settings: TunnelSettings,
        customRules: List<RoutingRule>,
        hasProxyTarget: Boolean,
        includeRemoteRuleSets: Boolean,
        localRuleSetPaths: Map<String, String>
    ): Pair<JSONObject, Int> {
        val rules = JSONArray()
        val ruleSets = JSONArray()
        val flags = settings.routingFlags

        // 1. Sniff & hijack all DNS (both protocol-sniffed and port 53)
        rules.put(JSONObject().put("action", "sniff"))
        rules.put(JSONObject().apply {
            put("type", "logical")
            put("mode", "or")
            put("rules", JSONArray().apply {
                put(JSONObject().put("protocol", "dns"))
                put(JSONObject().put("port", 53))
            })
            put("action", "hijack-dns")
        })

        // 2. Block QUIC if anti-DPI toggle enabled
        if (flags.blockQuic) {
            rules.put(JSONObject().apply {
                put("protocol", "quic")
                put("action", "reject")
            })
        }

        // 3. Bypass LAN / Private IPs
        if (flags.bypassLan) {
            rules.put(JSONObject().apply {
                put("ip_is_private", true)
                put("outbound", "direct")
            })
        }

        // 4. Custom user rules (sorted by priority)
        customRules
            .filter { it.enabled && it.pattern.isNotBlank() }
            .sortedBy { it.priority }
            .forEach { rule ->
                val obj = JSONObject()
                val pat = rule.pattern.trim()
                when (rule.matchTypeEnum) {
                    RuleMatchType.DOMAIN -> obj.put("domain", JSONArray().put(pat))
                    RuleMatchType.DOMAIN_SUFFIX -> obj.put("domain_suffix", JSONArray().put(pat))
                    RuleMatchType.DOMAIN_KEYWORD -> obj.put("domain_keyword", JSONArray().put(pat))
                    RuleMatchType.IP_CIDR -> obj.put("ip_cidr", JSONArray().put(pat))
                    RuleMatchType.PORT -> {
                        val portNum = pat.toIntOrNull()
                        if (portNum != null) obj.put("port", JSONArray().put(portNum))
                        else obj.put("port_range", JSONArray().put(pat))
                    }
                }
                when (rule.actionEnum) {
                    RuleAction.PROXY -> obj.put("outbound", "proxy")
                    RuleAction.DIRECT -> obj.put("outbound", "direct")
                    RuleAction.BLOCK -> obj.put("action", "reject")
                }
                rules.put(obj)
            }

        // 5. AdBlock rule set (prefer instant local cached `.srs` file to avoid blocking startup)
        if (flags.blockAds && !flags.globalProxy) {
            val localAds = localRuleSetPaths["geosite-ads"]?.takeIf { it.isNotBlank() }
            if (localAds != null) {
                rules.put(JSONObject().apply {
                    put("rule_set", "geosite-ads")
                    put("action", "reject")
                })
                ruleSets.put(JSONObject().apply {
                    put("tag", "geosite-ads")
                    put("type", "local")
                    put("format", "binary")
                    put("path", localAds)
                })
            } else if (includeRemoteRuleSets) {
                rules.put(JSONObject().apply {
                    put("rule_set", "geosite-ads")
                    put("action", "reject")
                })
                ruleSets.put(JSONObject().apply {
                    put("tag", "geosite-ads")
                    put("type", "remote")
                    put("format", "binary")
                    put("url", URL_GEOSITE_ADS)
                    if (hasProxyTarget) put("download_detour", "proxy")
                })
            }
        }

        // 6. Regional bypass: instant offline ccTLD rules + cached local (or optional remote) `.srs` sets
        if (flags.bypassRegion && !flags.globalProxy) {
            val code = normalizeRegionCode(flags.regionCode)
            val suffixes = regionDomainSuffixes(code)
            if (suffixes.isNotEmpty()) {
                rules.put(JSONObject().apply {
                    put("domain_suffix", JSONArray(suffixes))
                    put("outbound", "direct")
                })
            }
            val matchedTags = JSONArray()
            if (code in SUPPORTED_GEOSITE_REGIONS) {
                val gsTag = "geosite-$code"
                val localGs = localRuleSetPaths[gsTag]?.takeIf { it.isNotBlank() }
                if (localGs != null) {
                    matchedTags.put(gsTag)
                    ruleSets.put(JSONObject().apply {
                        put("tag", gsTag)
                        put("type", "local")
                        put("format", "binary")
                        put("path", localGs)
                    })
                } else if (includeRemoteRuleSets) {
                    matchedTags.put(gsTag)
                    ruleSets.put(JSONObject().apply {
                        put("tag", gsTag)
                        put("type", "remote")
                        put("format", "binary")
                        put("url", geositeRegionUrl(code))
                        if (hasProxyTarget) put("download_detour", "proxy")
                    })
                }
            }
            val giTag = "geoip-$code"
            val localGi = localRuleSetPaths[giTag]?.takeIf { it.isNotBlank() }
            if (localGi != null) {
                matchedTags.put(giTag)
                ruleSets.put(JSONObject().apply {
                    put("tag", giTag)
                    put("type", "local")
                    put("format", "binary")
                    put("path", localGi)
                })
            } else if (includeRemoteRuleSets) {
                matchedTags.put(giTag)
                ruleSets.put(JSONObject().apply {
                    put("tag", giTag)
                    put("type", "remote")
                    put("format", "binary")
                    put("url", geoipRegionUrl(code))
                    if (hasProxyTarget) put("download_detour", "proxy")
                })
            }
            if (matchedTags.length() > 0) {
                rules.put(JSONObject().apply {
                    put("rule_set", matchedTags)
                    put("outbound", "direct")
                })
            }
        }

        val routeObj = JSONObject().apply {
            put("auto_detect_interface", true)
            put("default_domain_resolver", "dns-local")
            put("rules", rules)
            if (ruleSets.length() > 0) put("rule_set", ruleSets)
            put("final", "proxy")
        }
        return routeObj to rules.length()
    }

    private fun splitEndpoint(endpoint: String): Pair<String, Int> {
        val trimmed = endpoint.trim()
        return if (trimmed.startsWith("[")) {
            val end = trimmed.indexOf(']')
            if (end > 0) {
                val host = trimmed.substring(1, end).ifBlank { "162.159.192.1" }
                val port = trimmed.substring(end + 1).removePrefix(":")
                    .toIntOrNull()?.takeIf { it in 1..65535 } ?: 2408
                host to port
            } else "162.159.192.1" to 2408
        } else {
            val idx = trimmed.lastIndexOf(':')
            if (idx > 0) {
                val host = trimmed.substring(0, idx).ifBlank { "162.159.192.1" }
                val port = trimmed.substring(idx + 1)
                    .toIntOrNull()?.takeIf { it in 1..65535 } ?: 2408
                host to port
            } else trimmed.ifBlank { "162.159.192.1" } to 2408
        }
    }

    private fun ensureCidr(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty() || s.contains("/")) return s
        return if (s.contains(":")) "$s/128" else "$s/32"
    }

    private fun isIpLiteral(host: String): Boolean {
        val h = host.trim('[', ']')
        return IPV4_REGEX.matches(h) || h.contains(':')
    }

    private fun normalizeRegionCode(raw: String): String =
        raw.trim().lowercase().filter { it in 'a'..'z' }.take(2).ifBlank { "ru" }

    private fun regionDomainSuffixes(rawCode: String): List<String> = when (normalizeRegionCode(rawCode)) {
        "ru" -> listOf(".ru", ".su", ".xn--p1ai")
        "cn" -> listOf(".cn")
        "ir" -> listOf(".ir")
        "by" -> listOf(".by", ".xn--90ais")
        "tr" -> listOf(".tr")
        "ua" -> listOf(".ua")
        "kz" -> listOf(".kz")
        else -> listOf(".${normalizeRegionCode(rawCode)}")
    }

    private fun sanitizeTag(raw: String): String =
        raw.trim().replace(Regex("[\\r\\n\\t]+"), " ").take(64).ifBlank { "node" }

    fun ruleSetCacheDir(context: Context): File =
        File(File(context.applicationContext.filesDir, "sing-box"), "rulesets").apply { mkdirs() }

    fun isValidRuleSetFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() <= 64L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(3)
                var read = 0
                while (read < 3) {
                    val n = input.read(header, read, 3 - read)
                    if (n <= 0) break
                    read += n
                }
                read == 3 &&
                    header[0] == 0x53.toByte() && // 'S'
                    header[1] == 0x52.toByte() && // 'R'
                    header[2] == 0x53.toByte()    // 'S'
            }
        }.getOrDefault(false)
    }

    fun findCachedRuleSets(context: Context): Map<String, String> {
        val dir = ruleSetCacheDir(context)
        val out = mutableMapOf<String, String>()
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".srs")) {
                if (isValidRuleSetFile(f)) {
                    out[f.name.removeSuffix(".srs")] = f.absolutePath
                } else {
                    runCatching { f.delete() }
                }
            }
        }
        return out
    }

    fun clearCachedRuleSets(context: Context) {
        runCatching {
            ruleSetCacheDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    fun requiredRuleSetDownloads(settings: TunnelSettings): List<Pair<String, String>> {
        val flags = settings.routingFlags
        if (flags.globalProxy) return emptyList()
        val list = mutableListOf<Pair<String, String>>()
        if (flags.blockAds) {
            list.add("geosite-ads" to URL_GEOSITE_ADS)
        }
        if (flags.bypassRegion) {
            val code = normalizeRegionCode(flags.regionCode)
            if (code in SUPPORTED_GEOSITE_REGIONS) {
                list.add("geosite-$code" to geositeRegionUrl(code))
            }
            list.add("geoip-$code" to geoipRegionUrl(code))
        }
        return list
    }

    private fun geositeRegionUrl(code: String) =
        "https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/geosite-category-gov-$code.srs"

    private fun geoipRegionUrl(code: String) =
        "https://raw.githubusercontent.com/SagerNet/sing-geoip/rule-set/geoip-$code.srs"

    const val LOCAL_MIXED_PORT = 2080
    private const val URL_GEOSITE_ADS =
        "https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/geosite-category-ads-all.srs"

    private val SUPPORTED_GEOSITE_REGIONS = setOf("ru", "cn", "ir")
}
