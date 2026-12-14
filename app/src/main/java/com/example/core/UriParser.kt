package com.example.core

import android.util.Base64
import com.example.model.ProtocolType
import com.example.model.SecurityMode
import com.example.model.TransportType
import com.example.model.VpnProfile
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

object UriParser {

    private val SUPPORTED_SCHEMES = listOf(
        "vless://", "vmess://", "trojan://", "ss://",
        "hy2://", "hysteria2://", "wg://", "wireguard://", "warp://"
    )

    fun parseBulk(rawInput: String, subscriptionId: String? = null): List<VpnProfile> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return emptyList()

        // 1. Check if JSON (sing-box config or single outbound)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val fromJson = parseSingBoxJson(trimmed, subscriptionId)
            if (fromJson.isNotEmpty()) return fromJson
        }

        // 2. Check if plain URI list directly
        val directLines = extractLines(trimmed)
        val directParsed = directLines.mapNotNull { parseSingleUri(it, subscriptionId) }
        if (directParsed.isNotEmpty()) return directParsed

        // 3. Attempt Base64 decoding (common subscription payload format)
        val decoded = decodeBase64Flexible(trimmed)
        if (decoded != null && decoded != trimmed) {
            if (decoded.trimStart().startsWith("{") || decoded.trimStart().startsWith("[")) {
                val fromJson = parseSingBoxJson(decoded, subscriptionId)
                if (fromJson.isNotEmpty()) return fromJson
            }
            val decodedLines = extractLines(decoded)
            return decodedLines.mapNotNull { parseSingleUri(it, subscriptionId) }
        }

        return emptyList()
    }

    fun isHttpSubscriptionUrl(input: String): Boolean {
        val t = input.trim()
        return (t.startsWith("https://", ignoreCase = true) || t.startsWith("http://", ignoreCase = true)) &&
            !t.contains("\n") && t.length <= 2048
    }

    private fun extractLines(text: String): List<String> =
        text.lineSequence()
            .map { it.trim() }
            .filter { line -> SUPPORTED_SCHEMES.any { line.startsWith(it, ignoreCase = true) } }
            .toList()

    fun parseSingleUri(uriString: String, subscriptionId: String? = null): VpnProfile? {
        val line = uriString.trim()
        return runCatching {
            when {
                line.startsWith("vless://", true) -> parseVless(line, subscriptionId)
                line.startsWith("vmess://", true) -> parseVmess(line, subscriptionId)
                line.startsWith("trojan://", true) -> parseTrojan(line, subscriptionId)
                line.startsWith("ss://", true) -> parseShadowsocks(line, subscriptionId)
                line.startsWith("hy2://", true) || line.startsWith("hysteria2://", true) ->
                    parseHysteria2(line, subscriptionId)
                line.startsWith("wg://", true) || line.startsWith("wireguard://", true) ||
                    line.startsWith("warp://", true) -> parseWireGuardOrWarp(line, subscriptionId)
                else -> null
            }
        }.getOrNull()
    }

    private fun parseVless(raw: String, subscriptionId: String?): VpnProfile? {
        val uri = safeParseUri(raw) ?: return null
        val host = uri.host?.trim('[', ']') ?: return null
        val port = if (uri.port in 1..65535) uri.port else 443
        val uuid = decodeUrl(uri.rawUserInfo ?: return null)
        val params = parseQuery(uri.rawQuery)
        val name = decodeUrl(uri.rawFragment.orEmpty()).ifBlank { "$host:$port" }
        val security = when (params["security"]?.lowercase()) {
            "reality" -> SecurityMode.REALITY.key
            "tls", "xtls" -> SecurityMode.TLS.key
            else -> if (!params["pbk"].isNullOrBlank()) SecurityMode.REALITY.key else SecurityMode.NONE.key
        }
        val transport = mapTransport(params["type"] ?: params["net"] ?: "tcp")
        val extra = buildMap {
            params["encryption"]?.takeIf { it != "none" && it.isNotBlank() }?.let { put("encryption", it) }
            params["headerType"]?.takeIf { it.isNotBlank() }?.let { put("headerType", it) }
            params["mode"]?.takeIf { it.isNotBlank() }?.let { put("mode", it) }
            params["extra"]?.takeIf { it.isNotBlank() }?.let { put("extra", it.take(2048)) }
            params["authority"]?.takeIf { it.isNotBlank() }?.let { put("authority", it) }
            params["packetEncoding"]?.takeIf { it.isNotBlank() }?.let { put("packetEncoding", it) }
        }.ifEmpty { null }

        return VpnProfile(
            name = name.take(160),
            protocol = ProtocolType.VLESS.key,
            address = host,
            port = port,
            uuid = uuid,
            flow = params["flow"].orEmpty(),
            security = security,
            sni = params["sni"] ?: params["peer"].orEmpty(),
            fingerprint = params["fp"].orEmpty().ifBlank { if (security != "none") "chrome" else "" },
            publicKey = params["pbk"].orEmpty(),
            shortId = params["sid"].orEmpty(),
            spiderX = params["spx"].orEmpty(),
            transport = transport,
            transportPath = params["path"].orEmpty(),
            transportHost = params["host"].orEmpty(),
            serviceName = params["serviceName"] ?: params["sn"].orEmpty(),
            alpn = params["alpn"].orEmpty(),
            allowInsecure = params["allowInsecure"] == "1" || params["insecure"] == "1" ||
                params["allowInsecure"].equals("true", true),
            extraParams = extra,
            subscriptionId = subscriptionId,
            rawUri = raw.take(4096)
        )
    }

    private fun parseVmess(raw: String, subscriptionId: String?): VpnProfile? {
        val payload = raw.removePrefix("vmess://").removePrefix("VMESS://").trim()
        val decoded = decodeBase64Flexible(payload) ?: return null
        val json = JSONObject(decoded)
        val host = json.optString("add").ifBlank { return null }
        val port = json.optString("port").toIntOrNull() ?: json.optInt("port", 443)
        val uuid = json.optString("id").ifBlank { return null }
        val name = json.optString("ps").ifBlank { "$host:$port" }
        val tls = json.optString("tls").equals("tls", true)
        val extra = buildMap {
            put("aid", json.optString("aid", "0"))
            put("scy", json.optString("scy", "auto"))
        }
        return VpnProfile(
            name = name.take(160),
            protocol = ProtocolType.VMESS.key,
            address = host,
            port = port.coerceIn(1, 65535),
            uuid = uuid,
            security = if (tls) SecurityMode.TLS.key else SecurityMode.NONE.key,
            sni = json.optString("sni").ifBlank { json.optString("host") },
            fingerprint = json.optString("fp", if (tls) "chrome" else ""),
            transport = mapTransport(json.optString("net", "tcp")),
            transportPath = json.optString("path"),
            transportHost = json.optString("host"),
            serviceName = if (json.optString("net") == "grpc") json.optString("path") else "",
            alpn = json.optString("alpn"),
            allowInsecure = json.optBoolean("skip-cert-verify", false),
            extraParams = extra,
            subscriptionId = subscriptionId,
            rawUri = raw.take(4096)
        )
    }

    private fun parseTrojan(raw: String, subscriptionId: String?): VpnProfile? {
        val uri = safeParseUri(raw) ?: return null
        val host = uri.host?.trim('[', ']') ?: return null
        val port = if (uri.port in 1..65535) uri.port else 443
        val password = decodeUrl(uri.rawUserInfo ?: return null)
        val params = parseQuery(uri.rawQuery)
        val name = decodeUrl(uri.rawFragment.orEmpty()).ifBlank { "$host:$port" }
        val sec = when (params["security"]?.lowercase()) {
            "reality" -> SecurityMode.REALITY.key
            "none" -> SecurityMode.NONE.key
            else -> SecurityMode.TLS.key
        }
        val extra = buildMap {
            params["mode"]?.takeIf { it.isNotBlank() }?.let { put("mode", it) }
            params["extra"]?.takeIf { it.isNotBlank() }?.let { put("extra", it.take(2048)) }
            params["authority"]?.takeIf { it.isNotBlank() }?.let { put("authority", it) }
        }.ifEmpty { null }
        return VpnProfile(
            name = name.take(160),
            protocol = ProtocolType.TROJAN.key,
            address = host,
            port = port,
            uuid = password,
            security = sec,
            sni = params["sni"] ?: params["peer"] ?: host,
            fingerprint = params["fp"].orEmpty().ifBlank { "chrome" },
            publicKey = params["pbk"].orEmpty(),
            shortId = params["sid"].orEmpty(),
            spiderX = params["spx"].orEmpty(),
            transport = mapTransport(params["type"] ?: "tcp"),
            transportPath = params["path"].orEmpty(),
            transportHost = params["host"].orEmpty(),
            serviceName = params["serviceName"].orEmpty(),
            alpn = params["alpn"].orEmpty(),
            allowInsecure = params["allowInsecure"] == "1" || params["insecure"] == "1",
            extraParams = extra,
            subscriptionId = subscriptionId,
            rawUri = raw.take(4096)
        )
    }

    private fun parseShadowsocks(raw: String, subscriptionId: String?): VpnProfile? {
        val body = raw.substringAfter("://")
        val fragment = body.substringAfter("#", "")
        val withoutFragment = body.substringBefore("#")
        val name = decodeUrl(fragment)
        val queryStr = withoutFragment.substringAfter("?", "")
        val mainPart = withoutFragment.substringBefore("?")

        val (method, password, host, port) = if (mainPart.contains("@")) {
            val userInfoRaw = mainPart.substringBefore("@")
            val hostPort = mainPart.substringAfter("@")
            val decodedUser = if (userInfoRaw.contains(":")) decodeUrl(userInfoRaw)
            else decodeBase64Flexible(userInfoRaw) ?: return null
            val m = decodedUser.substringBefore(":")
            val p = decodedUser.substringAfter(":", "")
            val (h, pt) = splitHostPort(hostPort, 8388) ?: return null
            Quad(m, p, h, pt)
        } else {
            val decoded = decodeBase64Flexible(mainPart) ?: return null
            val userPart = decoded.substringBeforeLast("@")
            val hostPort = decoded.substringAfterLast("@")
            val m = userPart.substringBefore(":")
            val p = userPart.substringAfter(":", "")
            val (h, pt) = splitHostPort(hostPort, 8388) ?: return null
            Quad(m, p, h, pt)
        }

        val params = parseQuery(queryStr)
        val extra = buildMap {
            put("method", method.ifBlank { "aes-256-gcm" })
            params["plugin"]?.let { put("plugin", it) }
        }
        return VpnProfile(
            name = name.ifBlank { "$host:$port" }.take(160),
            protocol = ProtocolType.SHADOWSOCKS.key,
            address = host,
            port = port,
            uuid = password,
            security = SecurityMode.NONE.key,
            transport = TransportType.TCP.key,
            extraParams = extra,
            subscriptionId = subscriptionId,
            rawUri = raw.take(4096)
        )
    }

    private fun parseHysteria2(raw: String, subscriptionId: String?): VpnProfile? {
        val uri = safeParseUri(raw) ?: return null
        val host = uri.host?.trim('[', ']') ?: return null
        val port = if (uri.port in 1..65535) uri.port else 443
        val auth = decodeUrl(uri.rawUserInfo.orEmpty())
        val params = parseQuery(uri.rawQuery)
        val name = decodeUrl(uri.rawFragment.orEmpty()).ifBlank { "$host:$port" }
        val extra = buildMap {
            params["obfs"]?.let { put("obfs", it) }
            params["obfs-password"]?.let { put("obfsPassword", it) }
            params["upmbps"]?.let { put("upMbps", it) }
            params["downmbps"]?.let { put("downMbps", it) }
        }.ifEmpty { null }
        return VpnProfile(
            name = name.take(160),
            protocol = ProtocolType.HYSTERIA2.key,
            address = host,
            port = port,
            uuid = auth,
            security = SecurityMode.TLS.key,
            sni = params["sni"] ?: host,
            alpn = params["alpn"] ?: "h3",
            allowInsecure = params["insecure"] == "1" || params["allowInsecure"] == "1",
            transport = TransportType.UDP.key,
            extraParams = extra,
            subscriptionId = subscriptionId,
            rawUri = raw.take(4096)
        )
    }

    private fun parseWireGuardOrWarp(raw: String, subscriptionId: String?): VpnProfile? {
        val isWarp = raw.startsWith("warp://", true)
        val uri = safeParseUri(raw) ?: return null
        val host = uri.host?.trim('[', ']') ?: if (isWarp) "162.159.192.1" else return null
        val port = if (uri.port in 1..65535) uri.port else 2408
        val privKey = decodeUrl(uri.rawUserInfo.orEmpty())
        val params = parseQuery(uri.rawQuery)
        val name = decodeUrl(uri.rawFragment.orEmpty()).ifBlank {
            if (isWarp) "WARP $host" else "WG $host:$port"
        }
        val extra = buildMap {
            params["address"]?.let { put("localAddress", it) }
            params["reserved"]?.let { put("reserved", it) }
            params["mtu"]?.let { put("mtu", it) }
            params["ifp"]?.let { put("noiseCount", it) }
            params["ifps"]?.let { put("noiseSize", it) }
            params["ifpd"]?.let { put("noiseDelay", it) }
            params["ifpm"]?.let { put("noiseMode", it) }
        }.ifEmpty { null }
        return VpnProfile(
            name = name.take(160),
            protocol = if (isWarp) ProtocolType.WARP.key else ProtocolType.WIREGUARD.key,
            address = host,
            port = port,
            uuid = privKey,
            publicKey = params["publickey"] ?: params["pbk"]
                ?: if (isWarp) "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=" else "",
            security = SecurityMode.NONE.key,
            transport = TransportType.UDP.key,
            extraParams = extra,
            subscriptionId = subscriptionId,
            rawUri = raw.take(4096)
        )
    }

    fun parseSingBoxJson(jsonText: String, subscriptionId: String? = null): List<VpnProfile> {
        val results = mutableListOf<VpnProfile>()
        runCatching {
            val outbounds: JSONArray = if (jsonText.trimStart().startsWith("[")) {
                JSONArray(jsonText)
            } else {
                val root = JSONObject(jsonText)
                when {
                    root.has("outbounds") -> root.getJSONArray("outbounds")
                    root.has("type") && root.has("server") -> JSONArray().put(root)
                    else -> JSONArray()
                }
            }
            for (i in 0 until outbounds.length()) {
                val obj = outbounds.optJSONObject(i) ?: continue
                val type = obj.optString("type").lowercase()
                val tag = obj.optString("tag").ifBlank { "Node ${i + 1}" }
                val server = obj.optString("server")
                val port = obj.optInt("server_port", 443)
                if (server.isBlank()) continue

                val tlsObj = obj.optJSONObject("tls")
                val realityObj = tlsObj?.optJSONObject("reality")
                val utlsObj = tlsObj?.optJSONObject("utls")
                val transportObj = obj.optJSONObject("transport")
                val security = when {
                    realityObj?.optBoolean("enabled", false) == true -> SecurityMode.REALITY.key
                    tlsObj?.optBoolean("enabled", false) == true -> SecurityMode.TLS.key
                    else -> SecurityMode.NONE.key
                }
                val alpnArr = tlsObj?.optJSONArray("alpn")
                val alpn = buildList {
                    if (alpnArr != null) {
                        for (j in 0 until alpnArr.length()) add(alpnArr.optString(j))
                    }
                }.joinToString(",")

                val mappedProto = when (type) {
                    "vless" -> ProtocolType.VLESS.key
                    "vmess" -> ProtocolType.VMESS.key
                    "trojan" -> ProtocolType.TROJAN.key
                    "shadowsocks" -> ProtocolType.SHADOWSOCKS.key
                    "hysteria2" -> ProtocolType.HYSTERIA2.key
                    "wireguard" -> if (tag.contains("warp", true)) ProtocolType.WARP.key else ProtocolType.WIREGUARD.key
                    else -> continue
                }
                val secret = when (type) {
                    "vless", "vmess" -> obj.optString("uuid")
                    "trojan", "shadowsocks", "hysteria2" -> obj.optString("password")
                    "wireguard" -> obj.optString("private_key")
                    else -> ""
                }
                val extra = buildMap {
                    if (type == "shadowsocks") put("method", obj.optString("method", "aes-256-gcm"))
                    if (type == "wireguard") {
                        val addrs = obj.optJSONArray("local_address")
                        if (addrs != null && addrs.length() > 0) {
                            val list = (0 until addrs.length()).map { addrs.optString(it) }
                            put("localAddress", list.joinToString(","))
                        }
                        val res = obj.optJSONArray("reserved")
                        if (res != null && res.length() > 0) {
                            put("reserved", (0 until res.length()).joinToString(",") { res.optInt(it).toString() })
                        }
                        if (obj.has("mtu")) put("mtu", obj.optInt("mtu", 1280).toString())
                    }
                }.ifEmpty { null }

                val headers = transportObj?.optJSONObject("headers")
                val profile = VpnProfile(
                    name = tag.take(160),
                    protocol = mappedProto,
                    address = server,
                    port = port.coerceIn(1, 65535),
                    uuid = secret,
                    flow = obj.optString("flow"),
                    security = security,
                    sni = tlsObj?.optString("server_name").orEmpty(),
                    fingerprint = utlsObj?.optString("fingerprint").orEmpty(),
                    publicKey = realityObj?.optString("public_key").orEmpty()
                        .ifBlank { obj.optString("peer_public_key") },
                    shortId = realityObj?.optString("short_id").orEmpty(),
                    transport = mapTransport(transportObj?.optString("type") ?: if (type == "wireguard" || type == "hysteria2") "udp" else "tcp"),
                    transportPath = transportObj?.optString("path").orEmpty(),
                    transportHost = headers?.optString("Host").orEmpty(),
                    serviceName = transportObj?.optString("service_name").orEmpty(),
                    alpn = alpn,
                    allowInsecure = tlsObj?.optBoolean("insecure", false) ?: false,
                    extraParams = extra,
                    subscriptionId = subscriptionId
                )
                results.add(profile.copy(rawUri = buildUri(profile)))
            }
        }
        return results
    }

    fun buildUri(profile: VpnProfile): String {
        val tag = encodeUrl(profile.name.ifBlank { "${profile.address}:${profile.port}" })
        val host = if (profile.address.contains(":") && !profile.address.startsWith("[")) {
            "[${profile.address}]"
        } else profile.address

        return when (profile.protocolEnum) {
            ProtocolType.VLESS -> {
                val q = linkedMapOf<String, String>()
                q["encryption"] = profile.extraParams?.get("encryption") ?: "none"
                if (profile.flow.isNotBlank()) q["flow"] = profile.flow
                q["security"] = profile.security
                q["type"] = profile.transport
                if (profile.sni.isNotBlank()) q["sni"] = profile.sni
                if (profile.fingerprint.isNotBlank()) q["fp"] = profile.fingerprint
                if (profile.security == SecurityMode.REALITY.key) {
                    if (profile.publicKey.isNotBlank()) q["pbk"] = profile.publicKey
                    if (profile.shortId.isNotBlank()) q["sid"] = profile.shortId
                    if (profile.spiderX.isNotBlank()) q["spx"] = profile.spiderX
                }
                if (profile.transportPath.isNotBlank()) q["path"] = profile.transportPath
                if (profile.transportHost.isNotBlank()) q["host"] = profile.transportHost
                if (profile.serviceName.isNotBlank()) q["serviceName"] = profile.serviceName
                if (profile.alpn.isNotBlank()) q["alpn"] = profile.alpn
                if (profile.allowInsecure) q["allowInsecure"] = "1"
                "vless://${encodeUrl(profile.uuid)}@$host:${profile.port}?${encodeQuery(q)}#$tag"
            }
            ProtocolType.TROJAN -> {
                val q = linkedMapOf<String, String>()
                q["security"] = profile.security
                q["type"] = profile.transport
                if (profile.sni.isNotBlank()) q["sni"] = profile.sni
                if (profile.fingerprint.isNotBlank()) q["fp"] = profile.fingerprint
                if (profile.transportPath.isNotBlank()) q["path"] = profile.transportPath
                if (profile.transportHost.isNotBlank()) q["host"] = profile.transportHost
                if (profile.serviceName.isNotBlank()) q["serviceName"] = profile.serviceName
                if (profile.alpn.isNotBlank()) q["alpn"] = profile.alpn
                if (profile.allowInsecure) q["allowInsecure"] = "1"
                "trojan://${encodeUrl(profile.uuid)}@$host:${profile.port}?${encodeQuery(q)}#$tag"
            }
            ProtocolType.VMESS -> {
                val json = JSONObject().apply {
                    put("v", "2")
                    put("ps", profile.name)
                    put("add", profile.address)
                    put("port", profile.port.toString())
                    put("id", profile.uuid)
                    put("aid", profile.extraParams?.get("aid") ?: "0")
                    put("scy", profile.extraParams?.get("scy") ?: "auto")
                    put("net", profile.transport)
                    put("host", profile.transportHost)
                    put("path", profile.transportPath.ifBlank { profile.serviceName })
                    put("tls", if (profile.security == SecurityMode.TLS.key) "tls" else "")
                    put("sni", profile.sni)
                    put("fp", profile.fingerprint)
                    put("alpn", profile.alpn)
                }
                val b64 = Base64.encodeToString(json.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                "vmess://$b64"
            }
            ProtocolType.SHADOWSOCKS -> {
                val method = profile.extraParams?.get("method") ?: "aes-256-gcm"
                val creds = Base64.encodeToString(
                    "$method:${profile.uuid}".toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
                )
                "ss://$creds@$host:${profile.port}#$tag"
            }
            ProtocolType.HYSTERIA2 -> {
                val q = linkedMapOf<String, String>()
                if (profile.sni.isNotBlank()) q["sni"] = profile.sni
                if (profile.allowInsecure) q["insecure"] = "1"
                profile.extraParams?.get("obfs")?.let { q["obfs"] = it }
                profile.extraParams?.get("obfsPassword")?.let { q["obfs-password"] = it }
                "hy2://${encodeUrl(profile.uuid)}@$host:${profile.port}?${encodeQuery(q)}#$tag"
            }
            ProtocolType.WIREGUARD, ProtocolType.WARP -> {
                val scheme = if (profile.protocolEnum == ProtocolType.WARP) "warp" else "wireguard"
                val q = linkedMapOf<String, String>()
                if (profile.publicKey.isNotBlank()) q["publickey"] = profile.publicKey
                profile.extraParams?.get("localAddress")?.let { q["address"] = it }
                profile.extraParams?.get("reserved")?.let { q["reserved"] = it }
                profile.extraParams?.get("mtu")?.let { q["mtu"] = it }
                "$scheme://${encodeUrl(profile.uuid)}@$host:${profile.port}?${encodeQuery(q)}#$tag"
            }
        }
    }

    private fun mapTransport(raw: String): String = when (raw.lowercase()) {
        "ws", "websocket" -> TransportType.WS.key
        "grpc" -> TransportType.GRPC.key
        "httpupgrade" -> TransportType.HTTPUPGRADE.key
        "h2", "http" -> TransportType.H2.key
        "xhttp", "splithttp" -> TransportType.XHTTP.key
        "udp", "kcp", "quic" -> TransportType.UDP.key
        else -> TransportType.TCP.key
    }

    private fun safeParseUri(raw: String): URI? = runCatching {
        URI(raw.replace(" ", "%20"))
    }.getOrNull()

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&")
            .filter { it.isNotBlank() }
            .associate { pair ->
                val k = decodeUrl(pair.substringBefore("="))
                val v = decodeUrl(pair.substringAfter("=", ""))
                k to v
            }
    }

    private fun encodeQuery(map: Map<String, String>): String =
        map.entries.joinToString("&") { "${encodeUrl(it.key)}=${encodeUrl(it.value)}" }

    private fun decodeUrl(s: String): String =
        runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)

    private fun encodeUrl(s: String): String =
        runCatching { URLEncoder.encode(s, "UTF-8").replace("+", "%20") }.getOrDefault(s)

    private fun splitHostPort(hostPort: String, defaultPort: Int): Pair<String, Int>? {
        val trimmed = hostPort.trim().trimEnd('/')
        return if (trimmed.startsWith("[")) {
            val end = trimmed.indexOf(']')
            if (end < 0) return null
            val host = trimmed.substring(1, end)
            val port = trimmed.substring(end + 1).removePrefix(":").toIntOrNull() ?: defaultPort
            host to port.coerceIn(1, 65535)
        } else {
            val idx = trimmed.lastIndexOf(':')
            if (idx <= 0) trimmed to defaultPort
            else {
                val host = trimmed.substring(0, idx)
                val port = trimmed.substring(idx + 1).toIntOrNull() ?: defaultPort
                host to port.coerceIn(1, 65535)
            }
        }
    }

    fun decodeBase64Flexible(input: String): String? = runCatching {
        val clean = input.replace("\\s+".toRegex(), "")
            .replace('-', '+')
            .replace('_', '/')
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        val bytes = runCatching { Base64.decode(padded, Base64.DEFAULT) }.getOrNull()
            ?: java.util.Base64.getDecoder().decode(padded)
        String(bytes, Charsets.UTF_8)
    }.getOrNull()

    private data class Quad(val a: String, val b: String, val c: String, val d: Int)
}
