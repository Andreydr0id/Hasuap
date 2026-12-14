package com.example

import android.util.Base64
import com.example.core.AppUpdateChecker
import com.example.core.ConfigBackupManager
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
import com.example.data.CloudVaultMirror
import com.example.data.LocalFirstSyncRepository
import com.example.data.LocalVaultRepository
import com.example.data.LocalVaultSnapshot
import com.example.data.PreferencesRepository
import com.example.model.AutoSelectConfig
import com.example.model.CustomQuickActionType
import com.example.model.CustomQuickTile
import com.example.model.CustomServiceTile
import com.example.model.CustomTileIcon
import com.example.model.IncyPreset
import com.example.model.ProtocolType
import com.example.model.ProxySpeedResult
import com.example.model.QuickSetupTileId
import com.example.model.RoutingRule
import com.example.model.RuleAction
import com.example.model.RuleMatchType
import com.example.model.SecurityMode
import com.example.model.SelectionMode
import com.example.model.SplitTunnelMode
import com.example.model.Subscription
import com.example.model.TileOrderManager
import com.example.model.TlsTricksConfig
import com.example.model.TransportType
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpConfig
import com.example.model.WarpMode
import com.example.vpn.ConnectionDropEvaluator
import com.example.vpn.SingBoxCoreBridge
import com.example.vpn.WatchdogAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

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

    @Test
    fun `Gemini probe detects 200 OK region-lock pages country codes flags and redirects`() {
        // Unlocked Wiz page with 45631641,null,true and supported ISO-3 country
        val unlockedHtml = """<script>window.wiz_global_data={"cfb2h":"boq_assistant-bard-web-server"};[45631641,null,true],[1,2,1,200,"usa"]</script>"""
        assertEquals(
            ServiceCheckStatus.AVAILABLE to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 200, "https://gemini.google.com/app?hl=en", unlockedHtml)
        )

        // 200 OK HTML with escaped apostrophe SSR region-lock message
        val escapedEnLock = """<html><body><h1>gemini isn&#39;t currently supported in your country</h1></body></html>"""
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 200, "https://gemini.google.com/app?hl=en", escapedEnLock)
        )

        // 200 OK HTML with Russian region-lock text
        val ruLock = """<html><body>gemini пока не поддерживается в вашей стране</body></html>"""
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 200, "https://gemini.google.com/app", ruLock)
        )

        // 200 OK HTML geolocated to Russia (common on mis-geolocated EU VPS)
        val misGeoVps = """<script>window.wiz_global_data={"cfb2h":"boq_assistant-bard-web-server"};[45631641,null,true],[1,2,1,200,"rus"]</script>"""
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 200, "https://gemini.google.com/app?hl=en", misGeoVps)
        )

        // 200 OK Wiz HTML with explicit 45631641,null,false
        val flagDisabled = """<script>window.wiz_global_data={"cfb2h":"boq_assistant-bard-web-server"};[45631641,null,false]</script>"""
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 200, "https://gemini.google.com/app?hl=en", flagDisabled)
        )

        // Complete 200 OK Wiz HTML with other 456xxxxx flags but missing 45631641,null,true
        val flagMissing = """<script>window.wiz_global_data={"cfb2h":"boq_assistant-bard-web-server"};[45612345,null,true]</script>"""
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 200, "https://gemini.google.com/app?hl=en", flagMissing, bodyTruncated = false)
        )

        // Redirect to supported-regions help page or Google sorry page
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 302, "https://support.google.com/gemini/answer/13575153", "")
        )
        assertEquals(
            ServiceCheckStatus.GEO_BLOCKED to ServiceFailReason.NONE,
            ServiceReachabilityChecker.classifyResponse(ProbeRule.GEMINI, 302, "https://www.google.com/sorry/index", "")
        )
    }

    @Test
    fun `LocalVaultRepository recovers safely from corrupted JSON and skips invalid array items`(): Unit = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val vaultFile = File(ctx.filesDir, "hasuap_local_vault.json")

        // Completely malformed JSON falls back to empty state without crashing
        vaultFile.writeText("{corrupt_json:::[", Charsets.UTF_8)
        val brokenRepo = LocalVaultRepository(ctx)
        assertFalse(brokenRepo.hasLocalData())
        assertTrue(brokenRepo.observeProfiles().first().isEmpty())

        // Partially valid vault: one corrupt/empty entry + one valid profile, plus bad settings type
        vaultFile.writeText(
            """
            {
              "version": 1,
              "profiles": [
                "unexpected_string_entry",
                {"address": ""},
                {"id": "p_ok", "name": "Valid Node", "protocol": "trojan", "address": "ok.example.com", "port": 99999}
              ],
              "subscriptions": [
                {"url": "bad"},
                {"id": "s_ok", "name": "Good Sub", "url": "https://sub.example.com/list"}
              ],
              "routingRules": [
                {"pattern": ""},
                {"id": "r_ok", "label": "Direct", "pattern": "local.test", "action": "direct"}
              ]
            }
            """.trimIndent(),
            Charsets.UTF_8
        )
        val partialRepo = LocalVaultRepository(ctx)
        val loadedProfiles = partialRepo.observeProfiles().first()
        val loadedSubs = partialRepo.observeSubscriptions().first()
        val loadedRules = partialRepo.observeRoutingRules().first()
        assertEquals(1, loadedProfiles.size)
        assertEquals("Valid Node", loadedProfiles.first().name)
        assertEquals(65535, loadedProfiles.first().port)
        assertEquals(1, loadedSubs.size)
        assertEquals("Good Sub", loadedSubs.first().name)
        assertEquals(1, loadedRules.size)
        assertEquals("local.test", loadedRules.first().pattern)

        vaultFile.delete()
    }

    @Test
    fun `ConfigBackupManager parseZipBackup enforces entry size limits and handles partial valid archives`() {
        val validZip = ByteArrayOutputStream().use { bos ->
            ZipOutputStream(bos).use { zos ->
                zos.putNextEntry(ZipEntry("profiles.txt"))
                zos.write("trojan://pass@fi.example.com:443#FI%20Node\n".toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("subscriptions.json"))
                zos.write("[broken_json".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            bos.toByteArray()
        }
        val parsed = ConfigBackupManager.parseZipBackup(validZip)
        assertEquals(1, parsed.profiles.size)
        assertEquals("FI Node", parsed.profiles.first().name)
        assertTrue(parsed.subscriptions.isEmpty())

        // Oversized (> 8 MB) entry must fail fast instead of exhausting heap
        val bombZip = ByteArrayOutputStream().use { bos ->
            ZipOutputStream(bos).use { zos ->
                zos.putNextEntry(ZipEntry("profiles.txt"))
                val chunk = ByteArray(1024 * 1024) { 'A'.code.toByte() }
                repeat(9) { zos.write(chunk) }
                zos.closeEntry()
            }
            bos.toByteArray()
        }
        val threw = runCatching { ConfigBackupManager.parseZipBackup(bombZip) }.isFailure
        assertTrue(threw)
    }

    @Test
    fun `SingBoxConfigCompiler disables cache_file on fallback and purges invalid srs files`() {
        val ctx = RuntimeEnvironment.getApplication()
        val node = VpnProfile(
            id = "p1",
            name = "Test",
            protocol = ProtocolType.TROJAN.key,
            address = "de.example.com",
            port = 443,
            uuid = "pass"
        )
        val noCache = SingBoxConfigCompiler.compile(
            profiles = listOf(node),
            selectedProfileId = "p1",
            settings = TunnelSettings(),
            rules = emptyList(),
            enableCacheFile = false
        )
        val exp = JSONObject(noCache.json).getJSONObject("experimental")
        assertFalse(exp.getJSONObject("cache_file").getBoolean("enabled"))

        val rsDir = SingBoxConfigCompiler.ruleSetCacheDir(ctx)
        rsDir.listFiles()?.forEach { it.delete() }

        val validSrs = File(rsDir, "geosite-ru.srs")
        validSrs.writeBytes(byteArrayOf(0x53, 0x52, 0x53, 0x02) + ByteArray(80) { 1 })
        val htmlPoison = File(rsDir, "geosite-ads.srs")
        htmlPoison.writeText("<html><body>502 Bad Gateway Error Page Exceeding 64 Bytes Limit For Test</body></html>")

        val found = SingBoxConfigCompiler.findCachedRuleSets(ctx)
        assertTrue(found.containsKey("geosite-ru"))
        assertFalse(found.containsKey("geosite-ads"))
        assertFalse(htmlPoison.exists())

        SingBoxConfigCompiler.clearCachedRuleSets(ctx)
    }

    @Test
    fun `SingBoxCoreBridge recovers dirty cache db when active marker survived unclean exit`() {
        val ctx = RuntimeEnvironment.getApplication()
        val workDir = File(ctx.filesDir, "sing-box").apply { mkdirs() }
        val marker = File(workDir, ".core_active")
        val cacheDb = File(workDir, "cache.db")
        val cacheShm = File(workDir, "cache.db-shm")
        val activeCfg = File(workDir, "active_config.json")

        cacheDb.writeText("corrupt-bbolt-bytes")
        cacheShm.writeText("corrupt-shm")
        activeCfg.writeText("{}")
        marker.writeText("1")

        // Dirty session marker present -> automatically purges cache.db* and keeps active_config.json
        assertTrue(SingBoxCoreBridge.recoverFromDirtyStateIfNeeded(ctx))
        assertFalse(marker.exists())
        assertFalse(cacheDb.exists())
        assertFalse(cacheShm.exists())
        assertTrue(activeCfg.exists())

        // Clean state -> no-op
        cacheDb.writeText("healthy-bbolt-bytes")
        assertFalse(SingBoxCoreBridge.recoverFromDirtyStateIfNeeded(ctx))
        assertTrue(cacheDb.exists())

        SingBoxCoreBridge.clearRuntimeCache(ctx)
        assertFalse(cacheDb.exists())
        activeCfg.delete()
    }

    @Test
    fun `TileOrderManager sanitizes custom orders distinguishes default vs empty and computes complements`() {
        // Null means uncustomized -> falls back to defaults
        assertNull(TileOrderManager.decodeTileCsv(null))
        assertEquals(TileOrderManager.DEFAULT_QUICK_SETUP_IDS, TileOrderManager.sanitizeQuickSetupIds(null))
        assertEquals(TileOrderManager.DEFAULT_SERVICE_IDS, TileOrderManager.sanitizeServiceIds(null))

        // Empty string preserves user's explicit choice to hide all tiles
        val decodedEmpty = TileOrderManager.decodeTileCsv("")
        assertNotNull(decodedEmpty)
        assertTrue(decodedEmpty!!.isEmpty())
        assertTrue(TileOrderManager.sanitizeQuickSetupIds(decodedEmpty).isEmpty())

        // Sanitizes unknown/duplicate IDs while preserving user order
        val customQuick = TileOrderManager.sanitizeQuickSetupIds(
            listOf("fake_ip", "unknown_tile", "warp", "fake_ip", "ech")
        )
        assertEquals(listOf("fake_ip", "warp", "ech"), customQuick)
        val availableQuick = TileOrderManager.availableQuickSetupTiles(customQuick).map { it.id }
        assertFalse("fake_ip" in availableQuick)
        assertTrue(QuickSetupTileId.TLS_FRAGMENT.id in availableQuick)

        val customServices = TileOrderManager.sanitizeServiceIds(
            listOf("signal", "bogus", "telegram", "signal", "spotify")
        )
        assertEquals(listOf("signal", "telegram", "spotify"), customServices)
        val availableServices = TileOrderManager.availableServiceTargets(customServices).map { it.id }
        assertFalse("signal" in availableServices)
        assertTrue("youtube" in availableServices)

        // Reorder bounds & swaps
        val reordered = TileOrderManager.reorderList(listOf("a", "b", "c", "d"), 0, 2)
        assertEquals(listOf("b", "c", "a", "d"), reordered)
        assertEquals(listOf("a", "b"), TileOrderManager.reorderList(listOf("a", "b"), -1, 1))

        val encoded = TileOrderManager.encodeTileCsv(listOf("telegram", "signal", "telegram"))
        assertEquals("telegram,signal", encoded)
        assertEquals(listOf("telegram", "signal"), TileOrderManager.decodeTileCsv(encoded))
    }

    @Test
    fun `CustomQuickTile and CustomServiceTile roundtrip JSON validate URLs and integrate with TileOrderManager`() {
        val quick1 = CustomQuickTile(
            id = "cq_de1",
            title = "DE Node",
            actionType = CustomQuickActionType.SWITCH_PROFILE,
            targetValue = "node_de_1",
            iconKey = CustomTileIcon.PUBLIC.key,
            accentTertiary = true
        )
        val quick2 = CustomQuickTile(
            id = "cq_dpi",
            title = "Anti-DPI",
            actionType = CustomQuickActionType.APPLY_PRESET,
            targetValue = IncyPreset.ANTI_DPI.key,
            iconKey = CustomTileIcon.SHIELD.key
        )
        val encodedQuick = TileOrderManager.encodeCustomQuickTiles(listOf(quick1, quick2))
        val decodedQuick = TileOrderManager.decodeCustomQuickTiles(encodedQuick)
        assertEquals(listOf(quick1, quick2), decodedQuick)

        // Resilient against malformed JSON or invalid items
        assertTrue(TileOrderManager.decodeCustomQuickTiles("{not-json").isEmpty())
        val mixedQuick = TileOrderManager.decodeCustomQuickTiles(
            """[{"id":"cq_ok","title":"Fast","actionType":"selection_mode","targetValue":"urltest"},{"id":"","title":"Bad","actionType":"apply_preset","targetValue":"x"},{"id":"cq_bad","title":"BadAct","actionType":"unknown","targetValue":"y"}]"""
        )
        assertEquals(1, mixedQuick.size)
        assertEquals("cq_ok", mixedQuick.first().id)

        // Custom service tiles validate public domains and reject localhost / private IPs
        val validSvc = CustomServiceTile(
            id = "cs_reddit",
            name = "Reddit",
            url = "reddit.com",
            iconKey = CustomTileIcon.CHAT.key,
            rule = ProbeRule.STRICT_GEO
        )
        val privateSvc = CustomServiceTile(
            id = "cs_lan",
            name = "Router",
            url = "http://192.168.1.1/"
        )
        assertNotNull(validSvc.toServiceTarget())
        assertEquals("https://reddit.com/", validSvc.toServiceTarget()!!.url)
        assertEquals(ProbeRule.STRICT_GEO, validSvc.toServiceTarget()!!.rule)
        assertNull(privateSvc.toServiceTarget())

        val encodedSvc = TileOrderManager.encodeCustomServiceTiles(listOf(validSvc, privateSvc))
        val decodedSvc = TileOrderManager.decodeCustomServiceTiles(encodedSvc)
        assertEquals(1, decodedSvc.size)
        assertEquals("cs_reddit", decodedSvc.first().id)
        assertEquals("https://reddit.com/", decodedSvc.first().url)
        assertEquals(ProbeRule.STRICT_GEO, decodedSvc.first().rule)

        // TileOrderManager preserves active custom IDs and exposes hidden custom tiles
        val activeQuick = TileOrderManager.sanitizeQuickSetupIds(
            raw = listOf("cq_de1", "warp", "cq_deleted"),
            customQuickIds = decodedQuick.map { it.id }.toSet()
        )
        assertEquals(listOf("cq_de1", "warp"), activeQuick)
        val hiddenCustomQuick = TileOrderManager.availableCustomQuickTiles(activeQuick, decodedQuick)
        assertEquals(listOf(quick2), hiddenCustomQuick)

        val activeSvc = TileOrderManager.sanitizeServiceIds(
            raw = listOf("youtube", "cs_reddit", "cs_gone"),
            customServiceIds = decodedSvc.map { it.id }.toSet()
        )
        assertEquals(listOf("youtube", "cs_reddit"), activeSvc)
        assertFalse("cs_reddit" in TileOrderManager.availableServiceTargets(activeSvc, decodedSvc).map { it.id })
        assertTrue("cs_reddit" in TileOrderManager.availableServiceTargets(listOf("youtube"), decodedSvc).map { it.id })
    }

    @Test
    fun `AutoSelectConfig rules control LatencyProber and SingBoxConfigCompiler`() {
        val infoNode = VpnProfile(
            id = "n_info",
            name = "INFO Expire 2026",
            protocol = ProtocolType.VLESS.key,
            address = "info.example.com",
            port = 443,
            uuid = "11111111-1111-1111-1111-111111111111",
            lastPingMs = 15
        )
        val fastDe = VpnProfile(
            id = "n_de",
            name = "DE Frankfurt",
            protocol = ProtocolType.VLESS.key,
            address = "de.example.com",
            port = 443,
            uuid = "22222222-2222-2222-2222-222222222222",
            lastPingMs = 45
        )
        val favFi = VpnProfile(
            id = "n_fi",
            name = "FI Helsinki",
            protocol = ProtocolType.VLESS.key,
            address = "fi.example.com",
            port = 443,
            uuid = "33333333-3333-3333-3333-333333333333",
            favorite = true,
            lastPingMs = 110
        )
        val slowNl = VpnProfile(
            id = "n_nl",
            name = "NL Amsterdam",
            protocol = ProtocolType.VLESS.key,
            address = "nl.example.com",
            port = 443,
            uuid = "44444444-4444-4444-4444-444444444444",
            lastPingMs = 420
        )
        val all = listOf(infoNode, fastDe, favFi, slowNl)

        // Exclude info node -> DE Frankfurt wins fastest
        val excludeSettings = TunnelSettings(
            selectionMode = SelectionMode.URLTEST.key,
            autoSelectConfig = AutoSelectConfig(
                excludeNameKeywords = "info, expire",
                maxPingMs = 200
            )
        )
        assertEquals("n_de", LatencyProber.selectBestNode(all, excludeSettings, null)?.id)

        // Prefer favorites -> FI Helsinki wins even though DE is faster
        val favSettings = excludeSettings.copy(
            autoSelectConfig = excludeSettings.autoSelectConfig.copy(preferFavorites = true)
        )
        assertEquals("n_fi", LatencyProber.selectBestNode(all, favSettings, null)?.id)

        // Preferred regions -> NL wins over DE when maxPingMs is disabled
        val regionSettings = TunnelSettings(
            selectionMode = SelectionMode.URLTEST.key,
            autoSelectConfig = AutoSelectConfig(
                excludeNameKeywords = "info",
                preferredRegions = "NL"
            )
        )
        assertEquals("n_nl", LatencyProber.selectBestNode(all, regionSettings, null)?.id)

        // Fallback sorted by ping with custom tolerance & interruptConnectionsOnSwitch
        val fallbackRules = AutoSelectConfig(
            excludeNameKeywords = "info",
            preferFavorites = false,
            fallbackSortByPing = true,
            fallbackToleranceMs = 450,
            interruptConnectionsOnSwitch = true
        )
        val roundtrip = AutoSelectConfig.fromMap(fallbackRules.toMap())
        assertEquals(fallbackRules, roundtrip)

        val fbSettings = TunnelSettings(
            selectionMode = SelectionMode.FALLBACK.key,
            autoSelectConfig = fallbackRules
        )
        assertEquals("n_de", LatencyProber.selectBestNode(all, fbSettings, null)?.id)

        val compiled = SingBoxConfigCompiler.compile(
            profiles = all,
            selectedProfileId = null,
            settings = fbSettings,
            rules = emptyList()
        )
        val outbounds = JSONObject(compiled.json).getJSONArray("outbounds")
        val byTag = (0 until outbounds.length())
            .map { outbounds.getJSONObject(it) }
            .associateBy { it.getString("tag") }

        val autoObj = byTag["auto"]!!
        val autoOutbounds = autoObj.getJSONArray("outbounds")
        val autoList = (0 until autoOutbounds.length()).map { autoOutbounds.getString(it) }
        assertFalse("INFO Expire 2026" in autoList)
        assertTrue("DE Frankfurt" in autoList)
        assertTrue(autoObj.getBoolean("interrupt_exist_connections"))

        val fbObj = byTag["fallback"]!!
        assertEquals(450, fbObj.getInt("tolerance"))
        assertEquals("30m", fbObj.getString("idle_timeout"))
        assertTrue(fbObj.getBoolean("interrupt_exist_connections"))
        val fbList = (0 until fbObj.getJSONArray("outbounds").length()).map {
            fbObj.getJSONArray("outbounds").getString(it)
        }
        assertEquals("DE Frankfurt", fbList.first())
        assertFalse("INFO Expire 2026" in fbList)

        // Verify reverse tag mapping and safe failover when favorite node timed out
        assertTrue(compiled.profileIdByTag.values.containsAll(listOf("n_de", "n_fi", "n_nl")))
        val deadFav = favFi.copy(lastPingMs = LatencyProber.PING_TIMEOUT)
        val failoverCompiled = SingBoxConfigCompiler.compile(
            profiles = listOf(deadFav, fastDe),
            selectedProfileId = null,
            settings = favSettings,
            rules = emptyList()
        )
        val failoverOutbounds = JSONObject(failoverCompiled.json).getJSONArray("outbounds")
        val failoverAuto = (0 until failoverOutbounds.length())
            .map { failoverOutbounds.getJSONObject(it) }
            .first { it.getString("tag") == "auto" }
            .getJSONArray("outbounds")
        val failoverIds = (0 until failoverAuto.length()).map {
            failoverCompiled.profileIdByTag[failoverAuto.getString(it)]
        }
        assertEquals(listOf("n_de"), failoverIds)
    }

    @Test
    fun warpProxyToWarp_detoursThroughSelectedNodeOrAutoOrFallback() {
        val node1 = VpnProfile(
            id = "srv_1",
            name = "DE Node",
            protocol = ProtocolType.VLESS.key,
            address = "de.example.com",
            port = 443,
            uuid = "11111111-1111-1111-1111-111111111111"
        )
        val node2 = VpnProfile(
            id = "srv_2",
            name = "NL Node",
            protocol = ProtocolType.VLESS.key,
            address = "nl.example.com",
            port = 443,
            uuid = "22222222-2222-2222-2222-222222222222"
        )
        val readyWarp = WarpConfig(
            enabled = true,
            mode = WarpMode.PROXY_TO_WARP.key,
            privateKey = "privKey==",
            peerPublicKey = "pubKey==",
            ipv4 = "172.16.0.2/32",
            endpoint = "162.159.192.1:2408"
        )

        val manualCompiled = SingBoxConfigCompiler.compile(
            profiles = listOf(node1, node2),
            selectedProfileId = "srv_2",
            settings = TunnelSettings(selectionMode = SelectionMode.MANUAL.key, warpConfig = readyWarp),
            rules = emptyList()
        )
        val manualWarpEp = JSONObject(manualCompiled.json)
            .getJSONArray("endpoints")
            .getJSONObject(0)
        assertEquals("warp-out", manualWarpEp.getString("tag"))
        assertEquals("NL Node", manualWarpEp.getString("detour"))

        val fallbackCompiled = SingBoxConfigCompiler.compile(
            profiles = listOf(node1, node2),
            selectedProfileId = "srv_2",
            settings = TunnelSettings(selectionMode = SelectionMode.FALLBACK.key, warpConfig = readyWarp),
            rules = emptyList()
        )
        val fallbackWarpEp = JSONObject(fallbackCompiled.json)
            .getJSONArray("endpoints")
            .getJSONObject(0)
        assertEquals("fallback", fallbackWarpEp.getString("detour"))

        val urlTestCompiled = SingBoxConfigCompiler.compile(
            profiles = listOf(node1, node2),
            selectedProfileId = "srv_2",
            settings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key, warpConfig = readyWarp),
            rules = emptyList()
        )
        val autoWarpEp = JSONObject(urlTestCompiled.json)
            .getJSONArray("endpoints")
            .getJSONObject(0)
        assertEquals("auto", autoWarpEp.getString("detour"))
    }

    @Test
    fun appUpdateChecker_parsesLatestStableTagOnly_andComparesSemver() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2.0", "1.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.1", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v2.0.0-beta.1", "1.0.0"))

        val releaseJson = """
            {
              "tag_name": "v1.3.0",
              "name": "Hasuap v1.3.0",
              "html_url": "https://github.com/Andreydr0id/Hasuap/releases/tag/v1.3.0",
              "draft": false,
              "prerelease": false,
              "body": "Stability & WARP proxy fixes",
              "assets": [
                {
                  "name": "hasuap-armeabi-v7a.apk",
                  "browser_download_url": "https://github.com/Andreydr0id/Hasuap/releases/download/v1.3.0/hasuap-armeabi-v7a.apk"
                },
                {
                  "name": "hasuap-universal-release.apk",
                  "browser_download_url": "https://github.com/Andreydr0id/Hasuap/releases/download/v1.3.0/hasuap-universal-release.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdateChecker.parseLatestReleaseJson(releaseJson, currentVersion = "1.0.0")
        assertNotNull(parsed)
        assertEquals("v1.3.0", parsed!!.latestTag)
        assertTrue(parsed.isUpdateAvailable)
        assertEquals(
            "https://github.com/Andreydr0id/Hasuap/releases/download/v1.3.0/hasuap-universal-release.apk",
            parsed.apkDownloadUrl
        )

        val prereleaseJson = """
            {
              "tag_name": "v2.0.0-rc1",
              "draft": false,
              "prerelease": true
            }
        """.trimIndent()
        assertNull(AppUpdateChecker.parseLatestReleaseJson(prereleaseJson, currentVersion = "1.0.0"))
    }

    @Test
    fun quickSetupTile_containsVpnToggleAndSanitizesProperly() {
        assertEquals(QuickSetupTileId.VPN_TOGGLE, QuickSetupTileId.fromId("vpn_toggle"))
        val availableByDefault = TileOrderManager.availableQuickSetupTiles(null)
        assertTrue(QuickSetupTileId.VPN_TOGGLE in availableByDefault)

        val customized = TileOrderManager.sanitizeQuickSetupIds(
            listOf(QuickSetupTileId.VPN_TOGGLE.id, QuickSetupTileId.WARP_DETOUR.id)
        )
        assertEquals(listOf("vpn_toggle", "warp"), customized)
        assertFalse(QuickSetupTileId.VPN_TOGGLE in TileOrderManager.availableQuickSetupTiles(customized))
    }

    @Test
    fun incyPresets_preserveHomeSelectionModeInsteadOfForcingUrlTest() {
        val manual = TunnelSettings(selectionMode = SelectionMode.MANUAL.key)
        assertEquals(SelectionMode.MANUAL.key, manual.applyPreset(IncyPreset.BALANCED).selectionMode)
        assertEquals(SelectionMode.MANUAL.key, manual.applyPreset(IncyPreset.ANTI_DPI).selectionMode)
        assertEquals(SelectionMode.MANUAL.key, manual.applyPreset(IncyPreset.REGIONAL).selectionMode)
        assertEquals(SelectionMode.MANUAL.key, manual.applyPreset(IncyPreset.WARP_CHAIN).selectionMode)

        val fallback = TunnelSettings(selectionMode = SelectionMode.FALLBACK.key)
        assertEquals(SelectionMode.FALLBACK.key, fallback.applyPreset(IncyPreset.BALANCED).selectionMode)
        assertEquals(SelectionMode.FALLBACK.key, fallback.applyPreset(IncyPreset.ANTI_DPI).selectionMode)
        assertEquals(SelectionMode.FALLBACK.key, fallback.applyPreset(IncyPreset.REGIONAL).selectionMode)
    }

    @Test
    fun lowPriorityServers_areDeprioritizedInAutoSelect_singBoxCompiler_andServiceMatcher() {
        val lowFast = VpnProfile(
            id = "p_low",
            name = "Low Fast",
            protocol = ProtocolType.VLESS.key,
            address = "low.example.com",
            port = 443,
            uuid = "11111111-1111-1111-1111-111111111111",
            lowPriority = true,
            lastPingMs = 18
        )
        val normalSlow = VpnProfile(
            id = "p_norm",
            name = "Normal Node",
            protocol = ProtocolType.VLESS.key,
            address = "norm.example.com",
            port = 443,
            uuid = "22222222-2222-2222-2222-222222222222",
            lastPingMs = 140
        )
        val favNode = VpnProfile(
            id = "p_fav",
            name = "Fav Node",
            protocol = ProtocolType.VLESS.key,
            address = "fav.example.com",
            port = 443,
            uuid = "33333333-3333-3333-3333-333333333333",
            favorite = true,
            lastPingMs = 95
        )

        // URLTEST prefers normal/favorite over fast lowPriority
        assertEquals(
            "p_fav",
            LatencyProber.selectBestNode(listOf(lowFast, normalSlow, favNode), SelectionMode.URLTEST, null, 50)?.id
        )
        // Only lowPriority reachable -> falls back cleanly to lowFast
        val downNorm = normalSlow.copy(lastPingMs = LatencyProber.PING_TIMEOUT)
        assertEquals(
            "p_low",
            LatencyProber.selectBestNode(listOf(lowFast, downNorm), SelectionMode.URLTEST, null, 50)?.id
        )

        // Prioritize puts favorite first and lowPriority last
        val prioritized = LatencyProber.prioritizeAutoCandidates(listOf(lowFast, normalSlow, favNode), AutoSelectConfig(preferFavorites = true))
        assertEquals(listOf("p_fav", "p_norm", "p_low"), prioritized.map { it.id })

        // SingBox auto urltest excludes lowPriority when normal candidates exist; fallback puts lowPriority last
        val compiled = SingBoxConfigCompiler.compile(
            profiles = listOf(lowFast, normalSlow, favNode),
            selectedProfileId = "p_fav",
            settings = TunnelSettings(selectionMode = SelectionMode.FALLBACK.key),
            rules = emptyList()
        )
        val outbounds = JSONObject(compiled.json).getJSONArray("outbounds")
        val byTag = (0 until outbounds.length()).map { outbounds.getJSONObject(it) }.associateBy { it.getString("tag") }
        val autoList = (0 until byTag["auto"]!!.getJSONArray("outbounds").length()).map {
            byTag["auto"]!!.getJSONArray("outbounds").getString(it)
        }
        assertFalse("Low Fast" in autoList)
        assertTrue("Normal Node" in autoList)
        assertTrue("Fav Node" in autoList)
        val fallbackList = (0 until byTag["fallback"]!!.getJSONArray("outbounds").length()).map {
            byTag["fallback"]!!.getJSONArray("outbounds").getString(it)
        }
        assertEquals("Low Fast", fallbackList.last())

        // ServiceServerMatcher puts favorite ahead of normal and lowPriority last
        val ordered = ServiceServerMatcher.orderCandidates(listOf(lowFast, normalSlow, favNode), activeProfileId = null)
        assertEquals(listOf("p_fav", "p_norm", "p_low"), ordered.map { it.id })
        val sortedResults = ServiceServerMatcher.sortResults(
            listOf(
                ServerServiceMatchResult(lowFast, ServerMatchStatus.AVAILABLE, latencyMs = 20),
                ServerServiceMatchResult(normalSlow, ServerMatchStatus.AVAILABLE, latencyMs = 150)
            )
        )
        assertEquals(listOf("p_norm", "p_low"), sortedResults.map { it.profile.id })
    }

    @Test
    fun localVaultRepository_setLowPriorityAndFavoriteAreMutuallyExclusiveAndPersistent(): Unit = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val vaultFile = File(ctx.filesDir, "hasuap_local_vault.json")
        vaultFile.delete()

        val repo = LocalVaultRepository(ctx)
        val id = repo.addProfile(
            VpnProfile(
                name = "Test Node",
                protocol = ProtocolType.VLESS.key,
                address = "test.example.com",
                port = 443,
                uuid = "11111111-1111-1111-1111-111111111111"
            )
        ).getOrThrow()

        repo.toggleFavorite(id, true).getOrThrow()
        var loaded = LocalVaultRepository(ctx).observeProfiles().first().first { it.id == id }
        assertTrue(loaded.favorite)
        assertFalse(loaded.lowPriority)

        repo.setLowPriority(id, true).getOrThrow()
        loaded = LocalVaultRepository(ctx).observeProfiles().first().first { it.id == id }
        assertTrue(loaded.lowPriority)
        assertFalse(loaded.favorite)

        repo.toggleFavorite(id, true).getOrThrow()
        loaded = LocalVaultRepository(ctx).observeProfiles().first().first { it.id == id }
        assertTrue(loaded.favorite)
        assertFalse(loaded.lowPriority)

        vaultFile.delete()
    }

    private class FakeCloudVaultMirror(
        var snapshot: LocalVaultSnapshot = LocalVaultSnapshot(),
        var shouldFail: Boolean = false
    ) : CloudVaultMirror {
        var overwriteCount: Int = 0
        var clearCount: Int = 0

        override suspend fun ensureUserDocument(): Result<Unit> =
            if (shouldFail) Result.failure(RuntimeException("offline")) else Result.success(Unit)

        override suspend fun fetchSnapshot(): Result<LocalVaultSnapshot> =
            if (shouldFail) Result.failure(RuntimeException("offline")) else Result.success(snapshot)

        override suspend fun overwriteSnapshot(snapshot: LocalVaultSnapshot): Result<Unit> {
            if (shouldFail) return Result.failure(RuntimeException("offline"))
            this.snapshot = snapshot
            overwriteCount++
            return Result.success(Unit)
        }

        override suspend fun clearAllUserData(): Result<Unit> {
            if (shouldFail) return Result.failure(RuntimeException("offline"))
            this.snapshot = LocalVaultSnapshot()
            clearCount++
            return Result.success(Unit)
        }
    }

    @Test
    fun localFirstSync_localSettingsAndSubscriptionOverwriteCloud() = runBlocking {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "sync_local_wins_${System.nanoTime()}").apply { mkdirs() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val local = LocalVaultRepository.inDirectory(dir)
            val localSubId = local.addSubscription(
                Subscription(name = "Local Sub", url = "https://local.example.com/sub")
            ).getOrThrow()
            local.saveTunnelSettings(TunnelSettings(selectionMode = SelectionMode.MANUAL.key)).getOrThrow()

            val fakeCloud = FakeCloudVaultMirror(
                snapshot = LocalVaultSnapshot(
                    subscriptions = listOf(
                        Subscription(id = "remote_sub", name = "Old Cloud Sub", url = "https://cloud.example.com/sub")
                    ),
                    settings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key),
                    hasCustomSettings = true,
                    hasCollectionsInitialized = true
                )
            )

            val syncRepo = LocalFirstSyncRepository(local, fakeCloud, scope, defaultDebounceMs = 10L)
            syncRepo.ensureUserDocument().getOrThrow()

            assertEquals(SelectionMode.MANUAL.key, local.currentSnapshot().settings.selectionMode)
            assertEquals(listOf(localSubId), local.currentSnapshot().subscriptions.map { it.id })
            assertEquals(SelectionMode.MANUAL.key, fakeCloud.snapshot.settings.selectionMode)
            assertEquals(listOf(localSubId), fakeCloud.snapshot.subscriptions.map { it.id })
            assertFalse(syncRepo.hasPendingSync.value)
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    @Test
    fun localFirstSync_emptyLocalHydratesOnceThenLocalChangesWin() = runBlocking {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "sync_hydrate_${System.nanoTime()}").apply { mkdirs() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val local = LocalVaultRepository.inDirectory(dir)
            val fakeCloud = FakeCloudVaultMirror(
                snapshot = LocalVaultSnapshot(
                    subscriptions = listOf(
                        Subscription(id = "cloud_sub_1", name = "Cloud Sub", url = "https://cloud.example.com/sub")
                    ),
                    settings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key),
                    hasCustomSettings = true,
                    hasCollectionsInitialized = true
                )
            )

            val syncRepo = LocalFirstSyncRepository(local, fakeCloud, scope, defaultDebounceMs = 10L)
            syncRepo.ensureUserDocument().getOrThrow()
            assertEquals(listOf("cloud_sub_1"), syncRepo.observeSubscriptions().first().map { it.id })

            syncRepo.saveTunnelSettings(TunnelSettings(selectionMode = SelectionMode.FALLBACK.key)).getOrThrow()
            val addedSubId = syncRepo.addSubscription(
                Subscription(name = "Second Sub", url = "https://second.example.com/sub")
            ).getOrThrow()

            repeat(30) {
                if (!syncRepo.hasPendingSync.value) return@repeat
                delay(20L)
            }
            assertEquals(SelectionMode.FALLBACK.key, fakeCloud.snapshot.settings.selectionMode)
            assertTrue(fakeCloud.snapshot.subscriptions.any { it.id == addedSubId })
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    @Test
    fun localFirstSync_offlineFailureKeepsLocalMutationsAndMarksPending() = runBlocking {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "sync_offline_${System.nanoTime()}").apply { mkdirs() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val local = LocalVaultRepository.inDirectory(dir)
            val fakeCloud = FakeCloudVaultMirror(shouldFail = true)
            val syncRepo = LocalFirstSyncRepository(local, fakeCloud, scope, defaultDebounceMs = 10L)

            val subId = syncRepo.addSubscription(
                Subscription(name = "Offline Sub", url = "https://offline.example.com/sub")
            ).getOrThrow()
            syncRepo.saveTunnelSettings(TunnelSettings(selectionMode = SelectionMode.MANUAL.key)).getOrThrow()
            delay(60L)

            assertEquals(SelectionMode.MANUAL.key, local.currentSnapshot().settings.selectionMode)
            assertEquals(listOf(subId), local.currentSnapshot().subscriptions.map { it.id })
            assertTrue(syncRepo.hasPendingSync.value)

            fakeCloud.shouldFail = false
            syncRepo.forcePushNow().getOrThrow()
            assertFalse(syncRepo.hasPendingSync.value)
            assertEquals(SelectionMode.MANUAL.key, fakeCloud.snapshot.settings.selectionMode)
            assertEquals(listOf(subId), fakeCloud.snapshot.subscriptions.map { it.id })
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    @Test
    fun connectionDropEvaluator_handlesWarmupOfflineResetsBackoffAndCoreCrash() {
        val eval = ConnectionDropEvaluator(
            warmupMs = 8_000L,
            maxConsecutiveFailures = 2,
            baseReconnectCooldownMs = 15_000L,
            maxReconnectCooldownMs = 120_000L
        )

        // Warmup suppresses probing right after connecting
        assertEquals(
            WatchdogAction.SKIP_WARMUP,
            eval.evaluatePreProbe(
                connectedAtMs = 10_000L,
                nowMs = 13_000L,
                coreDead = false,
                physicalNetworkAvailable = true,
                recentRxBytesPerSec = 0L
            )
        )

        // Offline skips without counting as drop
        assertEquals(
            WatchdogAction.SKIP_OFFLINE,
            eval.evaluatePreProbe(
                connectedAtMs = 10_000L,
                nowMs = 25_000L,
                coreDead = false,
                physicalNetworkAvailable = false,
                recentRxBytesPerSec = 0L
            )
        )
        assertEquals(0, eval.consecutiveFailures)

        // Active traffic counts as healthy and resets failures
        assertEquals(WatchdogAction.SUSPECT_RESET_NETWORK, eval.evaluateProbeOutcome(false))
        assertEquals(1, eval.consecutiveFailures)
        assertEquals(
            WatchdogAction.HEALTHY_RESET,
            eval.evaluatePreProbe(
                connectedAtMs = 10_000L,
                nowMs = 26_000L,
                coreDead = false,
                physicalNetworkAvailable = true,
                recentRxBytesPerSec = 8_192L
            )
        )
        assertEquals(0, eval.consecutiveFailures)

        // Two consecutive missed probes declare a drop
        assertEquals(WatchdogAction.SUSPECT_RESET_NETWORK, eval.evaluateProbeOutcome(false))
        assertEquals(WatchdogAction.DECLARE_DROP, eval.evaluateProbeOutcome(false))

        // Cooldown + exponential backoff
        assertTrue(eval.canTriggerAutoReconnect(30_000L))
        eval.recordAutoReconnect(30_000L)
        assertFalse(eval.canTriggerAutoReconnect(40_000L))
        assertTrue(eval.canTriggerAutoReconnect(45_000L))
        eval.recordAutoReconnect(45_000L)
        assertEquals(30_000L, eval.currentCooldownMs())
        assertFalse(eval.canTriggerAutoReconnect(65_000L))
        assertTrue(eval.canTriggerAutoReconnect(75_000L))

        // Core death declares drop immediately even during warmup
        assertEquals(
            WatchdogAction.DECLARE_DROP,
            eval.evaluatePreProbe(
                connectedAtMs = 100_000L,
                nowMs = 101_000L,
                coreDead = true,
                physicalNetworkAvailable = true,
                recentRxBytesPerSec = 0L
            )
        )
    }

    @Test
    fun autoPingScheduleHelper_defaultsTo5MinutesAndComputesRemainingDelay() {
        assertEquals(
            300_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 5,
                lastCompletedAtMs = 1_000_000L,
                nowMs = 1_000_000L
            )
        )
        assertEquals(
            180_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 5,
                lastCompletedAtMs = 1_000_000L,
                nowMs = 1_120_000L
            )
        )
        assertEquals(
            5_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 5,
                lastCompletedAtMs = 1_000_000L,
                nowMs = 1_400_000L
            )
        )
        // Clamping out-of-range minutes (0 -> 1 min, 9999 -> 1440 min)
        assertEquals(
            60_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 0,
                lastCompletedAtMs = 0L,
                nowMs = 1_000L
            )
        )
        assertEquals(
            1440L * 60_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 9999,
                lastCompletedAtMs = 0L,
                nowMs = 1_000L
            )
        )
    }

    @Test
    fun preferencesRepository_persistsAndClampsDropDetectionAndAutoPingPrefs() = runBlocking<Unit> {
        val ctx = RuntimeEnvironment.getApplication()
        val prefsRepo = PreferencesRepository(ctx)

        val initial = prefsRepo.prefs.first()
        assertTrue(initial.pingAutoRefreshEnabled)
        assertEquals(5, initial.pingAutoRefreshMinutes)
        assertTrue(initial.stealth.autoDetectDrop)
        assertTrue(initial.stealth.autoReconnectOnDrop)
        assertEquals(25, initial.stealth.dropCheckIntervalSec)

        prefsRepo.setPingAutoRefresh(enabled = false, minutes = 0)
        var updated = prefsRepo.prefs.first()
        assertFalse(updated.pingAutoRefreshEnabled)
        assertEquals(1, updated.pingAutoRefreshMinutes)

        prefsRepo.setPingAutoRefresh(enabled = true, minutes = 9999)
        updated = prefsRepo.prefs.first()
        assertTrue(updated.pingAutoRefreshEnabled)
        assertEquals(1440, updated.pingAutoRefreshMinutes)

        prefsRepo.updateStealth {
            it.copy(
                autoDetectDrop = false,
                autoReconnectOnDrop = false,
                dropCheckIntervalSec = 3
            )
        }
        updated = prefsRepo.prefs.first()
        assertFalse(updated.stealth.autoDetectDrop)
        assertFalse(updated.stealth.autoReconnectOnDrop)
        assertEquals(10, updated.stealth.dropCheckIntervalSec)

        // Restore sensible defaults so other tests remain unaffected
        prefsRepo.setPingAutoRefresh(enabled = true, minutes = 5)
        prefsRepo.updateStealth {
            it.copy(
                autoDetectDrop = true,
                autoReconnectOnDrop = true,
                dropCheckIntervalSec = 25
            )
        }
    }

    @Test
    fun localVault_persistsAndRestoresLastSpeedKbps() = runBlocking<Unit> {
        val ctx = RuntimeEnvironment.getApplication()
        val vault = LocalVaultRepository(ctx)
        val node = VpnProfile(
            id = "speed_persist_1",
            name = "DE Speed Node",
            protocol = ProtocolType.VLESS.key,
            address = "de.example.com",
            port = 443,
            uuid = "550e8400-e29b-41d4-a716-446655440000"
        )
        val assignedId = vault.addProfile(node).getOrThrow()
        vault.updateProfileSpeedsBatch(
            mapOf(assignedId to ProxySpeedResult(pingMs = 48, speedKbps = 64_500))
        )

        val reloaded = vault.reloadFromDisk()
        val saved = reloaded.profiles.firstOrNull { it.id == assignedId }
        assertNotNull(saved)
        assertEquals(48, saved!!.lastPingMs)
        assertEquals(64_500, saved.lastSpeedKbps)
    }
}
