package com.example

import android.util.Base64
import com.example.core.LatencyProber
import com.example.core.ProbeRule
import com.example.core.ServerMatchStatus
import com.example.core.ServerServiceMatchResult
import com.example.core.ServiceCheckStatus
import com.example.core.ServiceFailReason
import com.example.core.ServiceReachabilityChecker
import com.example.core.ServiceServerMatcher
import com.example.core.SingBoxConfigCompiler
import com.example.core.UriParser
import com.example.core.WarpClient
import com.example.core.XrayConfigCompiler
import com.example.model.IncyPreset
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
import com.example.model.WarpConfig
import com.example.model.WarpMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HasuapCoreTest {

    @Test
    fun `parse and round-trip VLESS Reality URI`() {
        val raw = "vless://550e8400-e29b-41d4-a716-446655440000@edge.example.com:443" +
            "?encryption=none&flow=xtls-rprx-vision&security=reality&sni=www.microsoft.com" +
            "&fp=chrome&pbk=TEST_PUBLIC_KEY_12345&sid=ab12cd34&spx=%2Fhello&type=tcp#DE%20Frankfurt"

        val parsed = UriParser.parseSingleUri(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals("DE Frankfurt", parsed.name)
        assertEquals(ProtocolType.VLESS, parsed.protocolEnum)
        assertEquals("edge.example.com", parsed.address)
        assertEquals(443, parsed.port)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", parsed.uuid)
        assertEquals("xtls-rprx-vision", parsed.flow)
        assertEquals(SecurityMode.REALITY, parsed.securityEnum)
        assertEquals("www.microsoft.com", parsed.sni)
        assertEquals("chrome", parsed.fingerprint)
        assertEquals("TEST_PUBLIC_KEY_12345", parsed.publicKey)
        assertEquals("ab12cd34", parsed.shortId)
        assertEquals("/hello", parsed.spiderX)
        assertEquals(TransportType.TCP, parsed.transportEnum)

        val rebuilt = UriParser.buildUri(parsed)
        val reparsed = UriParser.parseSingleUri(rebuilt)
        assertNotNull(reparsed)
        assertEquals(parsed.uuid, reparsed!!.uuid)
        assertEquals(parsed.publicKey, reparsed.publicKey)
        assertEquals(parsed.shortId, reparsed.shortId)
        assertEquals(parsed.sni, reparsed.sni)
        assertEquals(parsed.name, reparsed.name)
    }

    @Test
    fun `parse Base64 subscription payload with mixed protocols`() {
        val vmessJson = JSONObject().apply {
            put("v", "2")
            put("ps", "NL VMess")
            put("add", "nl.example.com")
            put("port", "8443")
            put("id", "11111111-1111-1111-1111-111111111111")
            put("net", "ws")
            put("path", "/ws")
            put("host", "cdn.example.com")
            put("tls", "tls")
        }.toString()
        val vmessUri = "vmess://" + Base64.encodeToString(vmessJson.toByteArray(), Base64.NO_WRAP)
        val trojanUri = "trojan://secretpass@fi.example.com:443?sni=fi.example.com#FI%20Trojan"
        val ssCreds = Base64.encodeToString("aes-256-gcm:mysspass".toByteArray(), Base64.NO_WRAP)
        val ssUri = "ss://$ssCreds@jp.example.com:8388#JP%20SS"
        val hy2Uri = "hy2://hy2pass@sg.example.com:443?sni=sg.example.com&obfs=salamander&obfs-password=obf#SG%20Hy2"
        val warpUri = "warp://privKeyBase64==@162.159.192.1:2408?reserved=12,34,56&mtu=1280#CF%20WARP"

        val bulk = listOf(vmessUri, trojanUri, ssUri, hy2Uri, warpUri).joinToString("\n")
        val encodedBulk = Base64.encodeToString(bulk.toByteArray(), Base64.NO_WRAP)

        val nodes = UriParser.parseBulk(encodedBulk, subscriptionId = "sub_1")
        assertEquals(5, nodes.size)
        assertEquals(ProtocolType.VMESS, nodes[0].protocolEnum)
        assertEquals(ProtocolType.TROJAN, nodes[1].protocolEnum)
        assertEquals(ProtocolType.SHADOWSOCKS, nodes[2].protocolEnum)
        assertEquals(ProtocolType.HYSTERIA2, nodes[3].protocolEnum)
        assertEquals(ProtocolType.WARP, nodes[4].protocolEnum)
        assertTrue(nodes.all { it.subscriptionId == "sub_1" })
        assertEquals("12,34,56", nodes[4].extraParams?.get("reserved"))
    }

    @Test
    fun `compile sing-box JSON includes urltest Reality TLS tricks WARP noise and split tunnel`() {
        val realityNode = VpnProfile(
            id = "p1",
            name = "DE Reality",
            protocol = ProtocolType.VLESS.key,
            address = "de.example.com",
            port = 443,
            uuid = "550e8400-e29b-41d4-a716-446655440000",
            flow = "xtls-rprx-vision",
            security = SecurityMode.REALITY.key,
            sni = "www.apple.com",
            fingerprint = "chrome",
            publicKey = "PUBKEY123",
            shortId = "01020304",
            lastPingMs = 42
        )
        val wsNode = VpnProfile(
            id = "p2",
            name = "FI Trojan WS",
            protocol = ProtocolType.TROJAN.key,
            address = "fi.example.com",
            port = 443,
            uuid = "pass123",
            security = SecurityMode.TLS.key,
            sni = "fi.example.com",
            transport = TransportType.WS.key,
            transportPath = "/ray",
            lastPingMs = 88
        )
        val settings = TunnelSettings(
            selectionMode = SelectionMode.URLTEST.key,
            tlsConfig = TlsTricksConfig(
                fragmentEnabled = true,
                fragmentLength = "10-30",
                fragmentInterval = "10-20",
                recordFragmentEnabled = true,
                mixedCaseSni = true,
                paddingEnabled = true,
                paddingSize = "100-220",
                echEnabled = true,
                muxEnabled = true,
                brutalEnabled = true
            ),
            warpConfig = WarpConfig(
                enabled = true,
                mode = WarpMode.PROXY_TO_WARP.key,
                privateKey = "PRIV_KEY_TEST==",
                reserved = "7,14,21",
                noiseEnabled = true,
                noiseMode = "m4",
                noiseCount = "5-10"
            ),
            splitTunnelMode = SplitTunnelMode.BYPASS.key,
            splitTunnelPackages = listOf("com.bank.app")
        )
        val customRules = listOf(
            RoutingRule(
                id = "r1",
                label = "Direct Local",
                matchType = RuleMatchType.DOMAIN_SUFFIX.key,
                pattern = "example.local",
                action = RuleAction.DIRECT.key,
                enabled = true,
                priority = 10
            )
        )

        val compiled = SingBoxConfigCompiler.compile(
            profiles = listOf(realityNode, wsNode),
            selectedProfileId = "p1",
            settings = settings,
            rules = customRules
        )
        assertTrue(compiled.warnings.isEmpty())

        val root = JSONObject(compiled.json)
        val outbounds = root.getJSONArray("outbounds")
        val byTag = (0 until outbounds.length())
            .map { outbounds.getJSONObject(it) }
            .associateBy { it.getString("tag") }

        assertEquals("selector", byTag["proxy"]?.getString("type"))
        assertEquals("warp-out", byTag["proxy"]?.getString("default"))
        assertEquals("urltest", byTag["auto"]?.getString("type"))

        val vlessOut = byTag["DE Reality"]!!
        assertEquals("vless", vlessOut.getString("type"))
        val vlessTls = vlessOut.getJSONObject("tls")
        assertTrue(vlessTls.getJSONObject("reality").getBoolean("enabled"))
        assertTrue(vlessTls.getBoolean("fragment"))
        assertTrue(vlessTls.getBoolean("record_fragment"))
        assertFalse(vlessTls.has("tls_tricks"))
        assertFalse(vlessOut.has("tls_fragment"))
        // Vision forbids mux
        assertFalse(vlessOut.has("multiplex"))

        val trojanOut = byTag["FI Trojan WS"]!!
        assertTrue(trojanOut.getJSONObject("multiplex").getBoolean("enabled"))
        assertTrue(trojanOut.getJSONObject("multiplex").getJSONObject("brutal").getBoolean("enabled"))

        val endpoints = root.getJSONArray("endpoints")
        val endpointsByTag = (0 until endpoints.length())
            .map { endpoints.getJSONObject(it) }
            .associateBy { it.getString("tag") }
        val warpOut = endpointsByTag["warp-out"]!!
        assertEquals("wireguard", warpOut.getString("type"))
        assertEquals("auto", warpOut.getString("detour"))
        assertFalse(warpOut.has("fake_packets_mode"))

        val tunIn = root.getJSONArray("inbounds").getJSONObject(0)
        val excluded = tunIn.getJSONArray("exclude_package")
        val excludedList = (0 until excluded.length()).map { excluded.getString(it) }
        assertTrue(excludedList.contains("com.bank.app"))
        assertTrue(excludedList.contains("app.hasuap.com"))

        // Round-trip sing-box JSON import picks up outbound nodes
        val imported = UriParser.parseSingBoxJson(compiled.json)
        assertEquals(2, imported.size) // DE Reality, FI Trojan WS

        val fallbackCompiled = SingBoxConfigCompiler.compile(
            profiles = listOf(realityNode, wsNode),
            selectedProfileId = "p1",
            settings = settings.copy(selectionMode = SelectionMode.FALLBACK.key),
            rules = customRules
        )
        val fallbackOutbounds = JSONObject(fallbackCompiled.json).getJSONArray("outbounds")
        val fallbackGroup = (0 until fallbackOutbounds.length())
            .map { fallbackOutbounds.getJSONObject(it) }
            .firstOrNull { it.getString("tag") == "fallback" }
        assertNotNull(fallbackGroup)
        assertEquals(300, fallbackGroup!!.getInt("tolerance"))
    }

    @Test
    fun `X25519 key generation clamps scalar and derives reserved bytes`() {
        val kp = WarpClient.generateX25519KeyPair()
        val priv = Base64.decode(kp.privateKey, Base64.NO_WRAP)
        val pub = Base64.decode(kp.publicKey, Base64.NO_WRAP)
        assertEquals(32, priv.size)
        assertEquals(32, pub.size)
        assertEquals(0, priv[0].toInt() and 7)
        assertEquals(0, priv[31].toInt() and 128)
        assertEquals(64, priv[31].toInt() and 64)

        val clientId = Base64.encodeToString(byteArrayOf(0x0A, 0x14, 0xFF.toByte()), Base64.NO_WRAP)
        assertEquals("10,20,255", WarpClient.deriveReservedBytes(clientId))
    }

    @Test
    fun `LatencyProber selectBestNode respects urltest tolerance fallback and manual`() {
        val slow = VpnProfile(id = "a", name = "A", lastPingMs = 95)
        val fast = VpnProfile(id = "b", name = "B", lastPingMs = 60)
        val down = VpnProfile(id = "c", name = "C", lastPingMs = LatencyProber.PING_TIMEOUT)

        // Within 50ms tolerance -> sticks to current
        val sticky = LatencyProber.selectBestNode(listOf(down, slow, fast), SelectionMode.URLTEST, "a", 50)
        assertEquals("a", sticky?.id)

        // Outside 20ms tolerance -> switches to fastest
        val switched = LatencyProber.selectBestNode(listOf(down, slow, fast), SelectionMode.URLTEST, "a", 20)
        assertEquals("b", switched?.id)

        // Fallback picks first reachable node in order
        val fb = LatencyProber.selectBestNode(listOf(down, slow, fast), SelectionMode.FALLBACK, "b", 50)
        assertEquals("a", fb?.id)

        // Manual keeps selected node even if down
        val manual = LatencyProber.selectBestNode(listOf(down, slow, fast), SelectionMode.MANUAL, "c", 50)
        assertEquals("c", manual?.id)
    }

    @Test
    fun `Incy presets configure TLS tricks and WARP appropriately`() {
        val base = TunnelSettings()
        val antiDpi = base.applyPreset(IncyPreset.ANTI_DPI)
        assertTrue(antiDpi.tlsConfig.fragmentEnabled)
        assertTrue(antiDpi.tlsConfig.recordFragmentEnabled)
        assertTrue(antiDpi.tlsConfig.mixedCaseSni)
        assertTrue(antiDpi.routingFlags.blockQuic)

        val warpChain = base.applyPreset(IncyPreset.WARP_CHAIN)
        assertTrue(warpChain.warpConfig.enabled)
        assertEquals(WarpMode.PROXY_TO_WARP, warpChain.warpConfig.modeEnum)
        assertTrue(warpChain.warpConfig.noiseEnabled)
    }

    @Test
    fun `buildCustomTarget validates public domains infers rules and rejects local hosts`() {
        val bare = ServiceReachabilityChecker.buildCustomTarget("reddit.com")
        assertNotNull(bare)
        assertEquals("https://reddit.com/", bare!!.url)
        assertEquals("reddit.com", bare.name)
        assertEquals(ProbeRule.STANDARD, bare.rule)

        val chatgpt = ServiceReachabilityChecker.buildCustomTarget("https://chatgpt.com/backend-api")
        assertNotNull(chatgpt)
        assertEquals(ProbeRule.OPENAI_API, chatgpt!!.rule)

        val gemini = ServiceReachabilityChecker.buildCustomTarget("gemini.google.com/app")
        assertNotNull(gemini)
        assertEquals(ProbeRule.GEMINI, gemini!!.rule)

        assertNull(ServiceReachabilityChecker.buildCustomTarget(""))
        assertNull(ServiceReachabilityChecker.buildCustomTarget("localhost"))
        assertNull(ServiceReachabilityChecker.buildCustomTarget("http://127.0.0.1:8080"))
        assertNull(ServiceReachabilityChecker.buildCustomTarget("http://192.168.1.1/admin"))
        assertNull(ServiceReachabilityChecker.buildCustomTarget("http://10.0.0.5"))
        assertNull(ServiceReachabilityChecker.buildCustomTarget("file:///etc/passwd"))
        assertNull(ServiceReachabilityChecker.buildCustomTarget("not a host"))
    }

    @Test
    fun `Xray and sing-box probe batch compilers build isolated 1-to-1 loopback configs`() {
        val vless = VpnProfile(
            id = "n1",
            name = "DE VLESS",
            protocol = ProtocolType.VLESS.key,
            address = "de.example.com",
            port = 443,
            uuid = "550e8400-e29b-41d4-a716-446655440000",
            security = SecurityMode.REALITY.key,
            sni = "www.microsoft.com",
            publicKey = "PUBKEY"
        )
        val hy2 = VpnProfile(
            id = "n2",
            name = "NL Hy2",
            protocol = ProtocolType.HYSTERIA2.key,
            address = "nl.example.com",
            port = 443,
            uuid = "secret"
        )
        val wg = VpnProfile(
            id = "n3",
            name = "FI WG",
            protocol = ProtocolType.WIREGUARD.key,
            address = "fi.example.com",
            port = 51820,
            uuid = "privKey==",
            publicKey = "pubKey=="
        )
        val badWg = VpnProfile(
            id = "n4",
            name = "Bad WG",
            protocol = ProtocolType.WIREGUARD.key,
            address = "bad.example.com",
            port = 51820,
            uuid = "privOnly==",
            publicKey = ""
        )

        val xrayBatch = XrayConfigCompiler.compileHttpProbeBatch(
            profiles = listOf(vless, hy2, wg),
            tlsConfig = TlsTricksConfig()
        )
        assertNotNull(xrayBatch)
        assertEquals(1, xrayBatch!!.nodeCount)
        assertTrue("n1" in xrayBatch.portByProfileId)
        val xrayJson = JSONObject(xrayBatch.configJson)
        assertEquals("http", xrayJson.getJSONArray("inbounds").getJSONObject(0).getString("protocol"))
        assertEquals(1, xrayJson.getJSONObject("routing").getJSONArray("rules").length())

        val sbBatch = SingBoxConfigCompiler.compileProbeBatch(
            profiles = listOf(hy2, wg, badWg),
            tlsConfig = TlsTricksConfig()
        )
        assertNotNull(sbBatch)
        assertEquals(2, sbBatch!!.portByProfileId.size)
        assertEquals(listOf("n4"), sbBatch.skippedIds)
        val sbJson = JSONObject(sbBatch.json)
        assertFalse(sbJson.getJSONObject("experimental").getJSONObject("cache_file").getBoolean("enabled"))
        assertEquals(2, sbJson.getJSONArray("inbounds").length())
        assertEquals("mixed", sbJson.getJSONArray("inbounds").getJSONObject(0).getString("type"))
        assertEquals(1, sbJson.getJSONArray("endpoints").length())
        assertEquals(1, sbJson.getJSONObject("dns").getJSONArray("rules").length())
    }

    @Test
    fun `ServiceServerMatcher ranks fastest available node ahead of faster geo-blocked node`() {
        val fastGeo = VpnProfile(id = "geo", name = "RU/HK Fast", lastPingMs = 30)
        val slowOk = VpnProfile(id = "ok_slow", name = "US Slow", lastPingMs = 210)
        val fastOk = VpnProfile(id = "ok_fast", name = "NL Fast", lastPingMs = 120)
        val blocked = VpnProfile(id = "blk", name = "Dead", lastPingMs = 50)
        val pending = VpnProfile(id = "pnd", name = "Queued", lastPingMs = 40)

        val sorted = ServiceServerMatcher.sortResults(
            listOf(
                ServerServiceMatchResult(pending, ServerMatchStatus.PENDING),
                ServerServiceMatchResult(blocked, ServerMatchStatus.BLOCKED),
                ServerServiceMatchResult(fastGeo, ServerMatchStatus.GEO_BLOCKED, latencyMs = 35, httpCode = 403),
                ServerServiceMatchResult(slowOk, ServerMatchStatus.AVAILABLE, latencyMs = 240, httpCode = 200),
                ServerServiceMatchResult(fastOk, ServerMatchStatus.AVAILABLE, latencyMs = 110, httpCode = 200)
            )
        )
        assertEquals(listOf("ok_fast", "ok_slow", "geo", "blk", "pnd"), sorted.map { it.profile.id })
    }

    @Test
    fun `messenger targets use live endpoints and verified-TLS 4xx classification keeps geo rules intact`() {
        val byId = ServiceReachabilityChecker.targets.associateBy { it.id }
        val tg = byId["telegram"]!!
        val wa = byId["whatsapp"]!!
        val sig = byId["signal"]!!

        assertFalse(tg.url.endsWith("/robots.txt"))
        assertTrue(tg.fallbackUrls.isNotEmpty())
        assertFalse(wa.url.endsWith("/favicon.ico"))
        assertTrue(wa.fallbackUrls.isNotEmpty())
        assertFalse(sig.url.endsWith("/robots.txt"))
        assertTrue(sig.fallbackUrls.isNotEmpty())

        // Verified TLS 400/404 on STANDARD without geo markers means the real origin responded
        assertEquals(
            ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.STANDARD, 404, "", "not found", verifiedTls = true)
        )
        assertEquals(
            ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.STANDARD, 400, "", "bad request", verifiedTls = true)
        )
        // Plain HTTP 404 remains blocked to avoid captive portal / ISP block page false positives
        assertEquals(
            ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.STANDARD, 404, "", "not found", verifiedTls = false)
        )
        // Geo-block markers and 451 still classify as GEO_BLOCKED
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.STANDARD, 403, "", "not available in your country", verifiedTls = true)
        )
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.STANDARD, 451, "", "", verifiedTls = true)
        )
        // Dedicated geo rules (Netflix 404, OpenAI/Strict 403) remain strict
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.NETFLIX, 404, "", "", verifiedTls = true)
        )
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.STRICT_GEO, 403, "", "", verifiedTls = true)
        )
        // 5xx remains blocked
        assertEquals(
            ServiceCheckStatus.BLOCKED to ServiceFailReason.HTTP_ERROR,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.STANDARD, 502, "", "", verifiedTls = true)
        )
    }
}
