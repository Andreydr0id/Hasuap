package com.example.core

import com.example.data.CoreEnginePreference
import com.example.model.ProtocolType
import com.example.model.SecurityMode
import com.example.model.SelectionMode
import com.example.model.TlsTricksConfig
import com.example.model.TransportType
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpMode
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder

data class CompiledXrayBridge(
    val configJson: String,
    val portByProfileId: Map<String, Int>,
    val ports: List<Int>,
    val nodeCount: Int
)

/**
 * Compiles Hasuap [VpnProfile] entries into a native **Xray-core v26.x** JSON configuration
 * exposing one loopback SOCKS5 (TCP + UDP) inbound per delegated server.
 *
 * `sing-box` handles the Android TUN device, DNS, split-tunneling, routing rules, AdBlock,
 * and WARP chaining, forwarding delegated servers seamlessly to `127.0.0.1:<port>` served by
 * a single native `libxray.so` subprocess. This gives full native support for Xray-only transports
 * such as **xHTTP / SplitHTTP** (including `mode` and `extra` JSON parameters) alongside
 * `VLESS/XTLS-Reality`, `xtls-rprx-vision`, `VMess`, `Trojan`, `Shadowsocks`, and TLS fragmentation.
 */
object XrayConfigCompiler {

    private const val MAX_DELEGATED_NODES = 32

    fun isXraySupportedProtocol(profile: VpnProfile): Boolean =
        when (profile.protocolEnum) {
            ProtocolType.VLESS,
            ProtocolType.VMESS,
            ProtocolType.TROJAN,
            ProtocolType.SHADOWSOCKS -> true
            ProtocolType.HYSTERIA2,
            ProtocolType.WIREGUARD,
            ProtocolType.WARP -> false
        }

    fun isXhttpProfile(profile: VpnProfile): Boolean {
        if (profile.transportEnum == TransportType.XHTTP) return true
        val raw = profile.rawUri.lowercase()
        return raw.contains("type=xhttp") ||
            raw.contains("type=splithttp") ||
            raw.contains("net=xhttp") ||
            raw.contains("net=splithttp")
    }

    fun shouldUseXray(profile: VpnProfile, preference: CoreEnginePreference): Boolean {
        if (!isXraySupportedProtocol(profile)) return false
        if (profile.address.isBlank() || profile.port !in 1..65535) return false
        return when (preference) {
            CoreEnginePreference.SING_BOX -> false
            CoreEnginePreference.XRAY -> true
            CoreEnginePreference.AUTO -> isXhttpProfile(profile)
        }
    }

    /**
     * Builds a single Xray-core bridge config for all profiles that should run on Xray-core.
     * Returns `null` when no active profile needs Xray-core (e.g. Pure WARP or `SING_BOX` mode
     * or `AUTO` mode with no `xHTTP` servers).
     */
    fun compileBridge(
        profiles: List<VpnProfile>,
        selectedProfileId: String?,
        settings: TunnelSettings,
        preference: CoreEnginePreference
    ): CompiledXrayBridge? {
        if (preference == CoreEnginePreference.SING_BOX) return null
        val warpDirect = settings.warpConfig.enabled &&
            settings.warpConfig.hasCredentials &&
            settings.warpConfig.modeEnum == WarpMode.DIRECT
        if (warpDirect) return null

        val candidates: List<VpnProfile> = if (settings.selectionModeEnum == SelectionMode.MANUAL && selectedProfileId != null) {
            val chosen = profiles.firstOrNull { it.id == selectedProfileId }
            if (chosen != null && shouldUseXray(chosen, preference)) listOf(chosen) else emptyList()
        } else {
            val supported = profiles
                .filter { it.id.isNotBlank() && shouldUseXray(it, preference) }
                .distinctBy { it.id }
            val rulesCfg = settings.autoSelectConfig
            val filtered = LatencyProber.filterAutoCandidates(supported, rulesCfg).ifEmpty { supported }
            val prefTokens = rulesCfg.preferredTokens()
            filtered
                .sortedWith(
                    compareBy<VpnProfile>(
                        { p -> if (p.id == selectedProfileId) -1 else 0 },
                        { p ->
                            when {
                                p.lowPriority -> 2
                                rulesCfg.preferFavorites && p.favorite -> 0
                                else -> 1
                            }
                        },
                        { p -> if (prefTokens.isNotEmpty() && LatencyProber.matchesAnyToken(p, prefTokens)) 0 else 1 },
                        { p ->
                            when {
                                p.lastPingMs in 1..60000 -> p.lastPingMs
                                p.lastPingMs == -1 -> 90000
                                else -> 99999
                            }
                        }
                    )
                )
                .take(MAX_DELEGATED_NODES)
        }

        if (candidates.isEmpty()) return null

        val ports = allocateLoopbackPorts(candidates.size)
        if (ports.size != candidates.size) return null

        val inbounds = JSONArray()
        val outbounds = JSONArray()
        val routingRules = JSONArray()
        val portById = linkedMapOf<String, Int>()
        val useFragment = settings.tlsConfig.fragmentEnabled

        candidates.forEachIndexed { idx, profile ->
            val port = ports[idx]
            val inTag = "socks-in-$idx"
            val outTag = "xray-out-$idx"
            portById[profile.id] = port

            inbounds.put(JSONObject().apply {
                put("tag", inTag)
                put("listen", "127.0.0.1")
                put("port", port)
                put("protocol", "socks")
                put("settings", JSONObject().apply {
                    put("auth", "noauth")
                    put("udp", true)
                    put("ip", "127.0.0.1")
                })
            })

            outbounds.put(buildOutbound(profile, outTag, settings.tlsConfig, useFragment))

            routingRules.put(JSONObject().apply {
                put("type", "field")
                put("inboundTag", JSONArray().put(inTag))
                put("outboundTag", outTag)
            })
        }

        if (useFragment) {
            outbounds.put(JSONObject().apply {
                put("tag", "fragment-out")
                put("protocol", "freedom")
                put("settings", JSONObject().apply {
                    put("domainStrategy", "UseIP")
                    put("fragment", JSONObject().apply {
                        put("packets", settings.tlsConfig.fragmentPackets.ifBlank { "tlshello" })
                        put("length", settings.tlsConfig.fragmentLength.ifBlank { "10-20" })
                        put("interval", settings.tlsConfig.fragmentInterval.ifBlank { "10-20" })
                    })
                })
            })
        }

        outbounds.put(JSONObject().apply {
            put("tag", "direct")
            put("protocol", "freedom")
        })

        val root = JSONObject().apply {
            put("log", JSONObject().apply {
                put("loglevel", "warning")
            })
            put("dns", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put("1.1.1.1")
                    put("8.8.8.8")
                    put("localhost")
                })
                put("queryStrategy", "UseIP")
            })
            put("inbounds", inbounds)
            put("outbounds", outbounds)
            put("routing", JSONObject().apply {
                put("domainStrategy", "AsIs")
                put("rules", routingRules)
            })
        }

        return CompiledXrayBridge(
            configJson = root.toString(2),
            portByProfileId = portById,
            ports = ports,
            nodeCount = candidates.size
        )
    }

    /**
     * Compiles an isolated Xray-core probe configuration exposing one loopback HTTP (`CONNECT`)
     * inbound per candidate [VpnProfile], mapped 1-to-1 via routing rules to its outbound.
     * Used by [ServiceServerMatcher] to test real HTTPS reachability and geo-restrictions
     * through each server in parallel without touching the active VPN tunnel.
     */
    fun compileHttpProbeBatch(
        profiles: List<VpnProfile>,
        tlsConfig: TlsTricksConfig
    ): CompiledXrayBridge? {
        val candidates = profiles.filter {
            it.id.isNotBlank() &&
                it.address.isNotBlank() &&
                it.port in 1..65535 &&
                isXraySupportedProtocol(it)
        }.distinctBy { it.id }
        if (candidates.isEmpty()) return null

        val ports = allocateLoopbackPorts(candidates.size)
        if (ports.size != candidates.size) return null

        val inbounds = JSONArray()
        val outbounds = JSONArray()
        val routingRules = JSONArray()
        val portById = linkedMapOf<String, Int>()
        val useFragment = tlsConfig.fragmentEnabled

        candidates.forEachIndexed { idx, profile ->
            val port = ports[idx]
            val inTag = "http-probe-in-$idx"
            val outTag = "xray-probe-out-$idx"
            portById[profile.id] = port

            inbounds.put(JSONObject().apply {
                put("tag", inTag)
                put("listen", "127.0.0.1")
                put("port", port)
                put("protocol", "http")
                put("settings", JSONObject().apply {
                    put("timeout", 15)
                    put("allowTransparent", false)
                })
            })

            outbounds.put(buildOutbound(profile, outTag, tlsConfig, useFragment))

            routingRules.put(JSONObject().apply {
                put("type", "field")
                put("inboundTag", JSONArray().put(inTag))
                put("outboundTag", outTag)
            })
        }

        if (useFragment) {
            outbounds.put(JSONObject().apply {
                put("tag", "fragment-out")
                put("protocol", "freedom")
                put("settings", JSONObject().apply {
                    put("domainStrategy", "UseIP")
                    put("fragment", JSONObject().apply {
                        put("packets", tlsConfig.fragmentPackets.ifBlank { "tlshello" })
                        put("length", tlsConfig.fragmentLength.ifBlank { "10-20" })
                        put("interval", tlsConfig.fragmentInterval.ifBlank { "10-20" })
                    })
                })
            })
        }

        outbounds.put(JSONObject().apply {
            put("tag", "direct")
            put("protocol", "freedom")
        })

        val root = JSONObject().apply {
            put("log", JSONObject().apply {
                put("loglevel", "error")
            })
            put("dns", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put("1.1.1.1")
                    put("8.8.8.8")
                    put("localhost")
                })
                put("queryStrategy", "UseIP")
            })
            put("inbounds", inbounds)
            put("outbounds", outbounds)
            put("routing", JSONObject().apply {
                put("domainStrategy", "AsIs")
                put("rules", routingRules)
            })
        }

        return CompiledXrayBridge(
            configJson = root.toString(2),
            portByProfileId = portById,
            ports = ports,
            nodeCount = candidates.size
        )
    }

    private fun buildOutbound(
        profile: VpnProfile,
        tag: String,
        tlsTricks: TlsTricksConfig,
        useFragment: Boolean
    ): JSONObject {
        val rawParams = parseRawUriQuery(profile.rawUri)
        val isXhttp = isXhttpProfile(profile)
        val transport = if (isXhttp) TransportType.XHTTP else profile.transportEnum
        val out = JSONObject().apply {
            put("tag", tag)
        }

        when (profile.protocolEnum) {
            ProtocolType.VLESS -> {
                out.put("protocol", "vless")
                val encryption = profile.extraParams?.get("encryption")
                    ?: rawParams["encryption"]
                    ?: "none"
                val user = JSONObject().apply {
                    put("id", profile.uuid.trim())
                    put("encryption", encryption.ifBlank { "none" })
                    // xtls-rprx-vision is only valid on TCP/raw transport (not xhttp/ws/grpc)
                    val flow = profile.flow.trim()
                    if (flow.isNotBlank() && transport == TransportType.TCP) {
                        put("flow", flow)
                    }
                }
                out.put("settings", JSONObject().apply {
                    put("vnext", JSONArray().put(JSONObject().apply {
                        put("address", profile.address.trim())
                        put("port", profile.port)
                        put("users", JSONArray().put(user))
                    }))
                })
            }

            ProtocolType.VMESS -> {
                out.put("protocol", "vmess")
                val security = profile.extraParams?.get("scy")?.ifBlank { "auto" } ?: "auto"
                val alterId = profile.extraParams?.get("aid")?.toIntOrNull() ?: 0
                out.put("settings", JSONObject().apply {
                    put("vnext", JSONArray().put(JSONObject().apply {
                        put("address", profile.address.trim())
                        put("port", profile.port)
                        put("users", JSONArray().put(JSONObject().apply {
                            put("id", profile.uuid.trim())
                            put("security", security)
                            put("alterId", alterId)
                        }))
                    }))
                })
            }

            ProtocolType.TROJAN -> {
                out.put("protocol", "trojan")
                out.put("settings", JSONObject().apply {
                    put("servers", JSONArray().put(JSONObject().apply {
                        put("address", profile.address.trim())
                        put("port", profile.port)
                        put("password", profile.uuid)
                    }))
                })
            }

            ProtocolType.SHADOWSOCKS -> {
                out.put("protocol", "shadowsocks")
                val method = profile.extraParams?.get("method")?.ifBlank { "aes-256-gcm" } ?: "aes-256-gcm"
                out.put("settings", JSONObject().apply {
                    put("servers", JSONArray().put(JSONObject().apply {
                        put("address", profile.address.trim())
                        put("port", profile.port)
                        put("method", method)
                        put("password", profile.uuid)
                    }))
                })
            }

            else -> {
                out.put("protocol", "freedom")
                return out
            }
        }

        // Stream settings (transport + TLS / Reality + optional TLS fragment dialerProxy)
        val networkName = when (transport) {
            TransportType.XHTTP -> "xhttp"
            TransportType.WS -> "ws"
            TransportType.GRPC -> "grpc"
            TransportType.HTTPUPGRADE -> "httpupgrade"
            TransportType.H2 -> "http"
            TransportType.UDP -> "kcp"
            TransportType.TCP -> "tcp"
        }

        val stream = JSONObject().apply {
            put("network", networkName)

            when (transport) {
                TransportType.XHTTP -> {
                    val path = profile.transportPath.ifBlank { rawParams["path"].orEmpty() }.ifBlank { "/" }
                    val host = profile.transportHost.ifBlank { rawParams["host"].orEmpty() }.trim()
                    val mode = (profile.extraParams?.get("mode") ?: rawParams["mode"].orEmpty()).trim()
                    val extraRaw = (profile.extraParams?.get("extra") ?: rawParams["extra"].orEmpty()).trim()
                    put("xhttpSettings", JSONObject().apply {
                        put("path", path)
                        if (host.isNotBlank()) put("host", host)
                        if (mode.isNotBlank()) put("mode", mode)
                        if (extraRaw.startsWith("{")) {
                            runCatching { JSONObject(extraRaw) }.getOrNull()?.let { parsedExtra ->
                                put("extra", parsedExtra)
                            }
                        }
                    })
                }

                TransportType.WS -> {
                    put("wsSettings", JSONObject().apply {
                        put("path", profile.transportPath.ifBlank { "/" })
                        val host = profile.transportHost.trim()
                        if (host.isNotBlank()) {
                            put("host", host)
                            put("headers", JSONObject().put("Host", host))
                        }
                    })
                }

                TransportType.GRPC -> {
                    val authority = (profile.extraParams?.get("authority") ?: rawParams["authority"].orEmpty()).trim()
                    val mode = (profile.extraParams?.get("mode") ?: rawParams["mode"].orEmpty()).trim()
                    put("grpcSettings", JSONObject().apply {
                        put("serviceName", profile.serviceName.ifBlank { "grpc" })
                        if (authority.isNotBlank()) put("authority", authority)
                        if (mode.equals("multi", ignoreCase = true)) put("multiMode", true)
                    })
                }

                TransportType.HTTPUPGRADE -> {
                    put("httpupgradeSettings", JSONObject().apply {
                        put("path", profile.transportPath.ifBlank { "/" })
                        val host = profile.transportHost.trim()
                        if (host.isNotBlank()) put("host", host)
                    })
                }

                TransportType.H2 -> {
                    put("httpSettings", JSONObject().apply {
                        put("path", profile.transportPath.ifBlank { "/" })
                        val host = profile.transportHost.trim()
                        if (host.isNotBlank()) put("host", JSONArray().put(host))
                    })
                }

                TransportType.TCP -> {
                    val headerType = (profile.extraParams?.get("headerType") ?: rawParams["headerType"].orEmpty()).trim()
                    if (headerType.equals("http", ignoreCase = true)) {
                        put("tcpSettings", JSONObject().apply {
                            put("header", JSONObject().apply {
                                put("type", "http")
                                put("request", JSONObject().apply {
                                    put("path", JSONArray().put(profile.transportPath.ifBlank { "/" }))
                                    val host = profile.transportHost.trim()
                                    if (host.isNotBlank()) {
                                        put("headers", JSONObject().put("Host", JSONArray().put(host)))
                                    }
                                })
                            })
                        })
                    }
                }

                TransportType.UDP -> Unit
            }

            if (profile.protocolEnum != ProtocolType.SHADOWSOCKS) {
                when (profile.securityEnum) {
                    SecurityMode.REALITY -> {
                        put("security", "reality")
                        val sni = profile.sni.trim().ifBlank { profile.address.trim() }
                        val fp = profile.fingerprint.trim()
                            .ifBlank { tlsTricks.utlsFingerprint.trim() }
                            .ifBlank { "chrome" }
                        val spx = profile.spiderX.trim().ifBlank { rawParams["spx"].orEmpty().trim() }.ifBlank { "/" }
                        put("realitySettings", JSONObject().apply {
                            put("serverName", sni)
                            put("fingerprint", fp)
                            put("publicKey", profile.publicKey.trim())
                            put("shortId", profile.shortId.trim())
                            put("spiderX", spx)
                        })
                    }

                    SecurityMode.TLS -> {
                        put("security", "tls")
                        val sni = profile.sni.trim().ifBlank { profile.address.trim() }
                        val fp = profile.fingerprint.trim().ifBlank { tlsTricks.utlsFingerprint.trim() }
                        val alpnList = profile.alpn.ifBlank { tlsTricks.alpn }
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                        put("tlsSettings", JSONObject().apply {
                            if (sni.isNotBlank()) put("serverName", sni)
                            put("allowInsecure", profile.allowInsecure || tlsTricks.allowInsecure)
                            if (fp.isNotBlank()) put("fingerprint", fp)
                            if (alpnList.isNotEmpty()) put("alpn", JSONArray(alpnList))
                        })
                    }

                    SecurityMode.NONE -> {
                        put("security", "none")
                    }
                }
            }

            // Apply Xray native TLS ClientHello fragmentation via freedom dialerProxy
            if (useFragment && profile.securityEnum != SecurityMode.NONE) {
                put("sockopt", JSONObject().apply {
                    put("dialerProxy", "fragment-out")
                    put("tcpNoDelay", true)
                })
            } else {
                put("sockopt", JSONObject().apply {
                    put("tcpNoDelay", true)
                })
            }
        }
        out.put("streamSettings", stream)

        // Xray forbids mux with xtls-rprx-vision and xHTTP (which manages its own HTTP multiplexing)
        val allowMux = tlsTricks.muxEnabled &&
            !profile.flow.contains("vision", ignoreCase = true) &&
            transport != TransportType.XHTTP
        if (allowMux) {
            out.put("mux", JSONObject().apply {
                put("enabled", true)
                put("concurrency", tlsTricks.muxMaxStreams.coerceIn(1, 32))
            })
        }

        return out
    }

    internal fun allocateLoopbackPorts(count: Int): List<Int> {
        val sockets = mutableListOf<ServerSocket>()
        return try {
            val loopback = InetAddress.getByName("127.0.0.1")
            repeat(count) {
                val ss = ServerSocket(0, 1, loopback).apply { reuseAddress = true }
                sockets.add(ss)
            }
            sockets.map { it.localPort }
        } catch (_: Exception) {
            (0 until count).map { 10810 + it }
        } finally {
            sockets.forEach { runCatching { it.close() } }
        }
    }

    private fun parseRawUriQuery(rawUri: String): Map<String, String> {
        if (rawUri.isBlank()) return emptyMap()
        val withoutFragment = rawUri.substringBefore('#')
        val query = withoutFragment.substringAfter('?', "")
        if (query.isBlank()) return emptyMap()
        return buildMap {
            query.split('&').forEach { pair ->
                if (pair.isBlank()) return@forEach
                val k = decodeUrl(pair.substringBefore('='))
                val v = decodeUrl(pair.substringAfter('=', ""))
                if (k.isNotBlank()) put(k, v)
            }
        }
    }

    private fun decodeUrl(s: String): String =
        runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)
}
