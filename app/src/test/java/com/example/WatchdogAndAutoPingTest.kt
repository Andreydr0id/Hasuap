package com.example

import com.example.data.LocalAppPrefs
import com.example.data.StealthKeepAliveConfig
import com.example.vpn.ConnectionDropEvaluator
import com.example.vpn.WatchdogAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchdogAndAutoPingTest {

    @Test
    fun defaults_matchExpectedValues() {
        val prefs = LocalAppPrefs()
        assertTrue(prefs.pingAutoRefreshEnabled)
        assertEquals(5, prefs.pingAutoRefreshMinutes)
        assertEquals(5, prefs.sanitizedPingAutoRefreshMinutes)
        assertTrue(prefs.stealth.autoDetectDrop)
        assertTrue(prefs.stealth.autoReconnectOnDrop)
        assertEquals(25, prefs.stealth.dropCheckIntervalSec)
        assertEquals(25, prefs.stealth.sanitizedDropCheckIntervalSec)

        val clampedPrefs = LocalAppPrefs(
            pingAutoRefreshMinutes = 0,
            stealth = StealthKeepAliveConfig(dropCheckIntervalSec = 999)
        )
        assertEquals(1, clampedPrefs.sanitizedPingAutoRefreshMinutes)
        assertEquals(300, clampedPrefs.stealth.sanitizedDropCheckIntervalSec)
    }

    @Test
    fun evaluator_handlesWarmupOfflineTrafficBypassAndCoreFailure() {
        val eval = ConnectionDropEvaluator(
            warmupMs = 8_000L,
            maxConsecutiveFailures = 2,
            baseReconnectCooldownMs = 15_000L,
            maxReconnectCooldownMs = 120_000L
        )

        assertEquals(
            WatchdogAction.SKIP_WARMUP,
            eval.evaluatePreProbe(
                connectedAtMs = 10_000L,
                nowMs = 14_000L,
                coreDead = false,
                physicalNetworkAvailable = true,
                recentRxBytesPerSec = 0L
            )
        )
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
        assertEquals(WatchdogAction.SUSPECT_RESET_NETWORK, eval.evaluateProbeOutcome(false))
        assertEquals(1, eval.consecutiveFailures)

        // Flowing RX bytes clears suspect failure counter
        assertEquals(
            WatchdogAction.HEALTHY_RESET,
            eval.evaluatePreProbe(
                connectedAtMs = 10_000L,
                nowMs = 27_000L,
                coreDead = false,
                physicalNetworkAvailable = true,
                recentRxBytesPerSec = 10_000L
            )
        )
        assertEquals(0, eval.consecutiveFailures)

        // Two missed probes confirm drop, then cooldown backs off exponentially
        assertEquals(WatchdogAction.SUSPECT_RESET_NETWORK, eval.evaluateProbeOutcome(false))
        assertEquals(WatchdogAction.DECLARE_DROP, eval.evaluateProbeOutcome(false))

        assertTrue(eval.canTriggerAutoReconnect(50_000L))
        eval.recordAutoReconnect(50_000L)
        assertFalse(eval.canTriggerAutoReconnect(60_000L))
        assertTrue(eval.canTriggerAutoReconnect(65_000L))
        eval.recordAutoReconnect(65_000L)
        assertEquals(30_000L, eval.currentCooldownMs())
        assertFalse(eval.canTriggerAutoReconnect(90_000L))
        assertTrue(eval.canTriggerAutoReconnect(95_000L))

        // Dead core triggers immediate drop even in warmup window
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
    fun autoPingDelay_computesRemainingIntervalAndClampsBounds() {
        assertEquals(
            300_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 5,
                lastCompletedAtMs = 100_000L,
                nowMs = 100_000L
            )
        )
        assertEquals(
            120_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 5,
                lastCompletedAtMs = 100_000L,
                nowMs = 280_000L
            )
        )
        assertEquals(
            5_000L,
            ConnectionDropEvaluator.computeNextPingDelayMs(
                intervalMinutes = 5,
                lastCompletedAtMs = 100_000L,
                nowMs = 500_000L
            )
        )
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
                intervalMinutes = 5000,
                lastCompletedAtMs = 0L,
                nowMs = 1_000L
            )
        )
    }
}
