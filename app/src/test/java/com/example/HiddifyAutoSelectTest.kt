package com.example

import com.example.core.HiddifyNodeHealthTracker
import com.example.core.LatencyProber
import com.example.core.ServiceServerMatcher
import com.example.i18n.EnglishStrings
import com.example.i18n.RussianStrings
import com.example.model.AutoSelectConfig
import com.example.model.AutoSelectStrategy
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.ui.formatSpeedLabel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HiddifyAutoSelectTest {

    @Before
    fun setUp() {
        HiddifyNodeHealthTracker.clear()
    }

    @After
    fun tearDown() {
        HiddifyNodeHealthTracker.clear()
    }

    @Test
    fun autoSelectConfig_roundTripsHiddifyFields() {
        val original = AutoSelectConfig(
            realProxyUrlTest = false,
            pingTtlSec = 600,
            antiFlapPenalty = false,
            excludeNoiseNodes = false,
            preferFavorites = true,
            fallbackSortByPing = true
        )
        val restored = AutoSelectConfig.fromMap(original.toMap())
        assertFalse(restored.realProxyUrlTest)
        assertEquals(600, restored.pingTtlSec)
        assertFalse(restored.antiFlapPenalty)
        assertFalse(restored.excludeNoiseNodes)
        assertTrue(restored.preferFavorites)
        assertTrue(restored.fallbackSortByPing)

        val defaults = AutoSelectConfig.fromMap(emptyMap<String, Any>())
        assertTrue(defaults.realProxyUrlTest)
        assertEquals(AutoSelectConfig.DEFAULT_PING_TTL_SEC, defaults.pingTtlSec)
        assertTrue(defaults.antiFlapPenalty)
        assertTrue(defaults.excludeNoiseNodes)
    }

    @Test
    fun noiseFilter_skipsSubscriptionBannersAndLoopbackButKeepsRealNodes() {
        val banner1 = VpnProfile(id = "b1", name = "📊 Остаток трафика: 84 GB", address = "1.1.1.1", port = 443, lastPingMs = 5)
        val banner2 = VpnProfile(id = "b2", name = "Info | Expire 2026-12-31", address = "2.2.2.2", port = 443, lastPingMs = 10)
        val loopback = VpnProfile(id = "b3", name = "DE Fast", address = "127.0.0.1", port = 443, lastPingMs = 1)
        val realDe = VpnProfile(id = "de", name = "Germany #1", address = "185.22.10.5", port = 443, lastPingMs = 55)
        val stubNode = VpnProfile(id = "stub", name = "TestStub", address = "", port = 443, lastPingMs = 70)

        assertTrue(HiddifyNodeHealthTracker.isNoiseNode(banner1))
        assertTrue(HiddifyNodeHealthTracker.isNoiseNode(banner2))
        assertTrue(HiddifyNodeHealthTracker.isNoiseNode(loopback))
        assertFalse(HiddifyNodeHealthTracker.isNoiseNode(realDe))
        assertFalse(HiddifyNodeHealthTracker.isNoiseNode(stubNode))

        val filtered = LatencyProber.filterAutoCandidates(
            profiles = listOf(banner1, banner2, loopback, realDe),
            rules = AutoSelectConfig(excludeNoiseNodes = true)
        )
        assertEquals(listOf("de"), filtered.map { it.id })

        val unfiltered = LatencyProber.filterAutoCandidates(
            profiles = listOf(banner1, realDe),
            rules = AutoSelectConfig(excludeNoiseNodes = false)
        )
        assertEquals(listOf("b1", "de"), unfiltered.map { it.id })
    }

    @Test
    fun pingFreshnessTtl_triggersOnlyWhenMissingOrExpired() {
        val now = 1_000_000_000L
        val node = VpnProfile(id = "n1", name = "FI #1", address = "95.217.10.2", port = 443, lastPingMs = 65)
        val node2 = VpnProfile(id = "n2", name = "NL #1", address = "95.217.10.3", port = 443, lastPingMs = 80)
        val cfg = TunnelSettings(
            selectionMode = SelectionMode.URLTEST.key,
            autoSelectConfig = AutoSelectConfig(autoProbeOnConnect = true, pingTtlSec = 300)
        )

        // Never tested in tracker -> needs fresh probe
        assertTrue(HiddifyNodeHealthTracker.needsFreshProbe(listOf(node, node2), cfg, nowMs = now))

        // Measured 60s ago -> fresh inside 300s TTL
        HiddifyNodeHealthTracker.recordSuccess("n1", viaProxyUrlTest = true, nowMs = now - 60_000L)
        assertFalse(HiddifyNodeHealthTracker.needsFreshProbe(listOf(node, node2), cfg, nowMs = now))

        // Measured 350s ago -> expired past 300s TTL
        HiddifyNodeHealthTracker.recordSuccess("n1", viaProxyUrlTest = true, nowMs = now - 350_000L)
        assertTrue(HiddifyNodeHealthTracker.needsFreshProbe(listOf(node, node2), cfg, nowMs = now))

        // Manual mode never triggers auto-probe
        val manualCfg = cfg.copy(selectionMode = SelectionMode.MANUAL.key)
        assertFalse(HiddifyNodeHealthTracker.needsFreshProbe(listOf(node, node2), manualCfg, nowMs = now))

        // TTL = 0 ("No expiry") avoids re-probe once any valid ping exists
        val noExpiryCfg = cfg.copy(autoSelectConfig = cfg.autoSelectConfig.copy(pingTtlSec = 0))
        assertFalse(HiddifyNodeHealthTracker.needsFreshProbe(listOf(node, node2), noExpiryCfg, nowMs = now))
    }

    @Test
    fun antiFlapPenalty_penalizesRecentlyDroppedNodeAndClearsOnSuccess() {
        val now = 2_000_000_000L
        val flappyFast = VpnProfile(id = "flappy", name = "Flappy NL", address = "10.0.0.1", port = 443, lastPingMs = 45)
        val steadyNode = VpnProfile(id = "steady", name = "Steady DE", address = "10.0.0.2", port = 443, lastPingMs = 85)
        val cfg = TunnelSettings(
            selectionMode = SelectionMode.URLTEST.key,
            urlTestToleranceMs = 50,
            autoSelectConfig = AutoSelectConfig(antiFlapPenalty = true)
        )

        // Before failure, flappyFast wins cleanly (45ms < 85ms)
        val before = LatencyProber.selectBestNode(listOf(flappyFast, steadyNode), cfg, currentSelectedId = null, nowMs = now)
        assertEquals("flappy", before?.id)

        // Record a recent tunnel drop on flappyFast -> adds decaying penalty (+500ms at t=0)
        HiddifyNodeHealthTracker.recordFailure("flappy", isDrop = true, nowMs = now - 10_000L)
        val penalizedScore = HiddifyNodeHealthTracker.effectiveScoreMs(flappyFast, cfg.autoSelectConfig, nowMs = now)
        assertTrue("Expected penalized score > steady (85ms), got $penalizedScore", penalizedScore > 200)

        val afterDrop = LatencyProber.selectBestNode(listOf(flappyFast, steadyNode), cfg, currentSelectedId = null, nowMs = now)
        assertEquals("steady", afterDrop?.id)

        // Once flappyFast succeeds again, penalty resets
        HiddifyNodeHealthTracker.recordSuccess("flappy", viaProxyUrlTest = true, nowMs = now + 1000L)
        val afterRecovery = LatencyProber.selectBestNode(listOf(flappyFast, steadyNode), cfg, currentSelectedId = null, nowMs = now + 2000L)
        assertEquals("flappy", afterRecovery?.id)
    }

    @Test
    fun selectBestNode_failsOverFromDeadFavoriteToHealthyRegularNode() {
        val deadFav = VpnProfile(
            id = "fav_dead",
            name = "Dead Fav",
            address = "198.51.100.1",
            port = 443,
            favorite = true,
            lastPingMs = LatencyProber.PING_TIMEOUT
        )
        val liveReg = VpnProfile(
            id = "reg_live",
            name = "Live Regular",
            address = "198.51.100.2",
            port = 443,
            favorite = false,
            lastPingMs = 75
        )
        val cfg = TunnelSettings(
            selectionMode = SelectionMode.FALLBACK.key,
            autoSelectConfig = AutoSelectConfig(preferFavorites = true, fallbackSortByPing = true)
        )

        val chosen = LatencyProber.selectBestNode(
            profiles = listOf(deadFav, liveReg),
            settings = cfg,
            currentSelectedId = "fav_dead"
        )
        assertEquals("reg_live", chosen?.id)
    }

    @Test
    fun buildUrlTestTarget_parsesCustomEndpointAndFallsBackSafely() {
        val cf = ServiceServerMatcher.buildUrlTestTarget("https://cp.cloudflare.com/generate_204")
        assertEquals("cp.cloudflare.com", cf.host)
        assertEquals("https://cp.cloudflare.com/generate_204", cf.url)

        val invalid = ServiceServerMatcher.buildUrlTestTarget("not-a-valid-url")
        assertEquals("www.gstatic.com", invalid.host)
        assertEquals("https://www.gstatic.com/generate_204", invalid.url)
    }

    @Test
    fun strategies_maxSpeedSwitchesEagerlyWhileFewerSwitchesStaysSticky() {
        val now = 3_000_000_000L
        val currentNode = VpnProfile(id = "cur", name = "Current NL", address = "10.0.1.1", port = 443, lastPingMs = 90)
        val fasterNode = VpnProfile(id = "fast", name = "Faster DE", address = "10.0.1.2", port = 443, lastPingMs = 60)

        // Preset defaults check + round-trip
        val speedSettings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key)
            .applyAutoSelectStrategy(AutoSelectStrategy.MAX_SPEED)
        assertEquals(AutoSelectStrategy.MAX_SPEED, speedSettings.autoSelectConfig.strategyEnum)
        assertEquals(15, speedSettings.urlTestToleranceMs)
        assertEquals(120, speedSettings.urlTestIntervalSec)
        assertTrue(speedSettings.autoSelectConfig.fallbackSortByPing)

        val stableSettings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key)
            .applyAutoSelectStrategy(AutoSelectStrategy.FEWER_SWITCHES)
        assertEquals(AutoSelectStrategy.FEWER_SWITCHES, stableSettings.autoSelectConfig.strategyEnum)
        assertEquals(250, stableSettings.urlTestToleranceMs)
        assertEquals(600, stableSettings.urlTestIntervalSec)
        assertEquals(900, stableSettings.autoSelectConfig.pingTtlSec)
        assertFalse(stableSettings.autoSelectConfig.interruptConnectionsOnSwitch)

        val restored = AutoSelectConfig.fromMap(stableSettings.autoSelectConfig.toMap())
        assertEquals(AutoSelectStrategy.FEWER_SWITCHES, restored.strategyEnum)

        // 30ms gain (90ms -> 60ms): MAX_SPEED switches immediately, FEWER_SWITCHES keeps healthy currentNode
        val speedPick = LatencyProber.selectBestNode(
            profiles = listOf(currentNode, fasterNode),
            settings = speedSettings,
            currentSelectedId = "cur",
            nowMs = now
        )
        assertEquals("fast", speedPick?.id)

        val stablePick = LatencyProber.selectBestNode(
            profiles = listOf(currentNode, fasterNode),
            settings = stableSettings,
            currentSelectedId = "cur",
            nowMs = now
        )
        assertEquals("cur", stablePick?.id)

        // If currentNode drops/fails, FEWER_SWITCHES immediately moves to fasterNode
        HiddifyNodeHealthTracker.recordFailure("cur", isDrop = true, nowMs = now - 5_000L)
        val stableAfterDrop = LatencyProber.selectBestNode(
            profiles = listOf(currentNode, fasterNode),
            settings = stableSettings,
            currentSelectedId = "cur",
            nowMs = now
        )
        assertEquals("fast", stableAfterDrop?.id)
    }

    @Test
    fun maxSpeedStrategy_prefersHigherMeasuredInternetSpeedOverLowerPing() {
        val now = 4_000_000_000L
        val lowPingLowBw = VpnProfile(
            id = "low_ping",
            name = "Low Ping Throttled",
            address = "10.0.2.1",
            port = 443,
            lastPingMs = 35,
            lastSpeedKbps = 8_000
        )
        val higherPingHighBw = VpnProfile(
            id = "high_bw",
            name = "High Throughput",
            address = "10.0.2.2",
            port = 443,
            lastPingMs = 70,
            lastSpeedKbps = 85_000
        )
        val speedSettings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key)
            .applyAutoSelectStrategy(AutoSelectStrategy.MAX_SPEED)

        val picked = LatencyProber.selectBestNode(
            profiles = listOf(lowPingLowBw, higherPingHighBw),
            settings = speedSettings,
            currentSelectedId = "low_ping",
            nowMs = now
        )
        assertEquals("high_bw", picked?.id)
    }

    @Test
    fun maxSpeedStrategy_keepsCurrentWithin15PercentAndSwitchesOnLargerGainOrDrop() {
        val now = 5_000_000_000L
        val current = VpnProfile(
            id = "cur",
            name = "Current 45 Mbps",
            address = "10.0.3.1",
            port = 443,
            lastPingMs = 55,
            lastSpeedKbps = 45_000
        )
        val slightlyFaster = VpnProfile(
            id = "slight",
            name = "Slightly Faster 49 Mbps",
            address = "10.0.3.2",
            port = 443,
            lastPingMs = 50,
            lastSpeedKbps = 49_000 // 45_000 >= 49_000 * 0.85 (41_650) -> stays on current
        )
        val muchFaster = VpnProfile(
            id = "much",
            name = "Much Faster 90 Mbps",
            address = "10.0.3.3",
            port = 443,
            lastPingMs = 65,
            lastSpeedKbps = 90_000 // 45_000 < 90_000 * 0.85 (76_500) -> switches
        )
        val speedSettings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key)
            .applyAutoSelectStrategy(AutoSelectStrategy.MAX_SPEED)

        val stayPick = LatencyProber.selectBestNode(
            profiles = listOf(current, slightlyFaster),
            settings = speedSettings,
            currentSelectedId = "cur",
            nowMs = now
        )
        assertEquals("cur", stayPick?.id)

        val switchPick = LatencyProber.selectBestNode(
            profiles = listOf(current, slightlyFaster, muchFaster),
            settings = speedSettings,
            currentSelectedId = "cur",
            nowMs = now
        )
        assertEquals("much", switchPick?.id)

        // If current node drops, anti-flap penalizes effectiveSpeedKbps and fails over even to slightlyFaster
        HiddifyNodeHealthTracker.recordFailure("cur", isDrop = true, nowMs = now - 5_000L)
        val dropFailoverPick = LatencyProber.selectBestNode(
            profiles = listOf(current, slightlyFaster),
            settings = speedSettings,
            currentSelectedId = "cur",
            nowMs = now
        )
        assertEquals("slight", dropFailoverPick?.id)
    }

    @Test
    fun needsFreshProbe_checksSpeedFreshnessUnderMaxSpeed() {
        val now = 6_000_000_000L
        val pingOnly1 = VpnProfile(id = "n1", name = "Node 1", address = "10.0.4.1", port = 443, lastPingMs = 40)
        val pingOnly2 = VpnProfile(id = "n2", name = "Node 2", address = "10.0.4.2", port = 443, lastPingMs = 60)
        val speedSettings = TunnelSettings(selectionMode = SelectionMode.URLTEST.key)
            .applyAutoSelectStrategy(AutoSelectStrategy.MAX_SPEED)

        // Even with fresh ping, MAX_SPEED with realProxyUrlTest requires speed measurement (> 0 Kbps)
        HiddifyNodeHealthTracker.recordSuccess("n1", viaProxyUrlTest = true, nowMs = now - 5_000L)
        assertTrue(HiddifyNodeHealthTracker.needsFreshProbe(listOf(pingOnly1, pingOnly2), speedSettings, nowMs = now))

        // Once speed is recorded and profile carries lastSpeedKbps, TTL (120s) keeps probe fresh
        val speedNode1 = pingOnly1.copy(lastSpeedKbps = 52_000)
        HiddifyNodeHealthTracker.recordSpeed("n1", pingMs = 40, speedKbps = 52_000, nowMs = now - 30_000L)
        assertFalse(HiddifyNodeHealthTracker.needsFreshProbe(listOf(speedNode1, pingOnly2), speedSettings, nowMs = now))

        // After speed TTL expires (> 120s), needsFreshProbe becomes true again
        HiddifyNodeHealthTracker.recordSpeed("n1", pingMs = 40, speedKbps = 52_000, nowMs = now - 150_000L)
        assertTrue(HiddifyNodeHealthTracker.needsFreshProbe(listOf(speedNode1, pingOnly2), speedSettings, nowMs = now))
    }

    @Test
    fun vpnProfile_toCreateMapIncludesClampedLastSpeedKbps() {
        val normal = VpnProfile(id = "p1", name = "Node", address = "1.2.3.4", port = 443, lastSpeedKbps = 75_200)
        assertEquals(75_200, normal.toCreateMap()["lastSpeedKbps"])

        val huge = normal.copy(lastSpeedKbps = 99_999_999)
        assertEquals(5_000_000, huge.toCreateMap()["lastSpeedKbps"])

        val low = normal.copy(lastSpeedKbps = -10)
        assertEquals(-2, low.toCreateMap()["lastSpeedKbps"])
    }

    @Test
    fun formatSpeedLabel_formatsKbpsAndMbps() {
        assertEquals(null, formatSpeedLabel(-1, RussianStrings))
        assertEquals(null, formatSpeedLabel(0, EnglishStrings))
        assertEquals("750 Кбит/с", formatSpeedLabel(750, RussianStrings))
        assertEquals("42.5 Mbps", formatSpeedLabel(42_500, EnglishStrings))
        assertEquals("125 Мбит/с", formatSpeedLabel(125_400, RussianStrings))
    }
}
