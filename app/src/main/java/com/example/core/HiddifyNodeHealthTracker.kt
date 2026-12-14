package com.example.core

import com.example.model.AutoSelectConfig
import com.example.model.AutoSelectStrategy
import com.example.model.ProxySpeedResult
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import java.util.concurrent.ConcurrentHashMap

/**
 * Hiddify-style runtime server health, freshness, noise-filtering, and anti-flap scoring tracker.
 *
 * Keeps in-memory probe timestamps and decaying failure penalties per profile ID so auto-selection:
 * 1) Automatically detects stale latency/speed caches and re-probes on connect when TTL expires.
 * 2) Applies a decaying anti-flap penalty to recently failed/dropped nodes instead of trusting
 *    one-off low pings or bursty speeds on unstable servers.
 * 3) Filters subscription status/banner/loopback rows automatically before scoring.
 */
object HiddifyNodeHealthTracker {

    private const val PENALTY_WINDOW_MS = 10 * 60_000L
    private const val PENALTY_PER_FAILURE_MS = 250
    private const val DROP_BONUS_FAILURE = 2
    private const val MAX_PENALTY_MS = 2000

    private val LOOPBACK_OR_INVALID_HOSTS = setOf(
        "127.0.0.1",
        "0.0.0.0",
        "localhost",
        "::1",
        "[::1]",
        "::"
    )

    private val NOISE_WORD_TOKENS = listOf(
        "traffic",
        "remaining",
        "expire",
        "expired",
        "reset",
        "website",
        "support",
        "channel",
        "telegram",
        "billing",
        "days left",
        "data left",
        "остаток",
        "трафик",
        "истекает",
        "истек",
        "подписка",
        "продлить",
        "сброс"
    )

    private val NOISE_WORD_REGEX = Regex(
        pattern = "(?:^|[\\s|\\[\\]():/_\\-•·])(info|inf|status|plan|ad|promo)(?:$|[\\s|\\[\\]():/_\\-•·])",
        option = RegexOption.IGNORE_CASE
    )

    data class NodeHealthRecord(
        val lastTestedAtMs: Long = 0L,
        val lastSuccessAtMs: Long = 0L,
        val lastFailedAtMs: Long = 0L,
        val consecutiveFailures: Int = 0,
        val lastMeasuredViaProxy: Boolean = false,
        val lastSpeedKbps: Int = -1,
        val lastSpeedTestedAtMs: Long = 0L
    )

    private val records = ConcurrentHashMap<String, NodeHealthRecord>()

    fun recordSuccess(
        profileId: String,
        viaProxyUrlTest: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (profileId.isBlank()) return
        records.compute(profileId) { _, prev ->
            val current = prev ?: NodeHealthRecord()
            current.copy(
                lastTestedAtMs = nowMs,
                lastSuccessAtMs = nowMs,
                lastFailedAtMs = 0L,
                consecutiveFailures = 0,
                lastMeasuredViaProxy = viaProxyUrlTest
            )
        }
    }

    fun recordFailure(
        profileId: String,
        isDrop: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (profileId.isBlank()) return
        records.compute(profileId) { _, prev ->
            val current = prev ?: NodeHealthRecord()
            val withinWindow = current.lastFailedAtMs > 0L && (nowMs - current.lastFailedAtMs) <= PENALTY_WINDOW_MS
            val baseCount = if (withinWindow) current.consecutiveFailures else 0
            val increment = if (isDrop) DROP_BONUS_FAILURE else 1
            current.copy(
                lastTestedAtMs = nowMs,
                lastFailedAtMs = nowMs,
                consecutiveFailures = (baseCount + increment).coerceAtMost(8)
            )
        }
    }

    fun recordSpeed(
        profileId: String,
        pingMs: Int,
        speedKbps: Int,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (profileId.isBlank()) return
        records.compute(profileId) { _, prev ->
            val current = prev ?: NodeHealthRecord()
            if (speedKbps > 0) {
                current.copy(
                    lastTestedAtMs = nowMs,
                    lastSuccessAtMs = nowMs,
                    lastFailedAtMs = 0L,
                    consecutiveFailures = 0,
                    lastMeasuredViaProxy = true,
                    lastSpeedKbps = speedKbps,
                    lastSpeedTestedAtMs = nowMs
                )
            } else if (speedKbps == LatencyProber.SPEED_TIMEOUT || pingMs == LatencyProber.PING_TIMEOUT) {
                val withinWindow = current.lastFailedAtMs > 0L && (nowMs - current.lastFailedAtMs) <= PENALTY_WINDOW_MS
                val baseCount = if (withinWindow) current.consecutiveFailures else 0
                current.copy(
                    lastTestedAtMs = nowMs,
                    lastFailedAtMs = nowMs,
                    consecutiveFailures = (baseCount + 1).coerceAtMost(8),
                    lastMeasuredViaProxy = true,
                    lastSpeedKbps = if (speedKbps != LatencyProber.SPEED_UNTESTED) speedKbps else current.lastSpeedKbps,
                    lastSpeedTestedAtMs = if (speedKbps != LatencyProber.SPEED_UNTESTED) nowMs else current.lastSpeedTestedAtMs
                )
            } else if (pingMs > 0) {
                current.copy(
                    lastTestedAtMs = nowMs,
                    lastSuccessAtMs = nowMs,
                    lastFailedAtMs = 0L,
                    consecutiveFailures = 0,
                    lastMeasuredViaProxy = true
                )
            } else {
                current
            }
        }
    }

    fun recordBatch(
        results: Map<String, Int>,
        viaProxyUrlTest: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        results.forEach { (id, pingMs) ->
            if (pingMs > 0) {
                recordSuccess(id, viaProxyUrlTest = viaProxyUrlTest, nowMs = nowMs)
            } else if (pingMs == LatencyProber.PING_TIMEOUT) {
                recordFailure(id, isDrop = false, nowMs = nowMs)
            }
        }
    }

    fun recordSpeedBatch(
        results: Map<String, ProxySpeedResult>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        results.forEach { (id, res) ->
            recordSpeed(id, res.pingMs, res.speedKbps, nowMs = nowMs)
        }
    }

    fun recordOf(profileId: String): NodeHealthRecord? =
        profileId.takeIf { it.isNotBlank() }?.let { records[it] }

    /**
     * Decaying latency penalty (ms) for nodes with recent URLTest failures or tunnel drops.
     */
    fun penaltyMs(
        profileId: String,
        rules: AutoSelectConfig,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (!rules.antiFlapPenalty || profileId.isBlank()) return 0
        val rec = records[profileId] ?: return 0
        if (rec.consecutiveFailures <= 0 || rec.lastFailedAtMs <= 0L) return 0
        val (windowMs, perFailMs, maxPenalty) = when (rules.strategyEnum) {
            AutoSelectStrategy.MAX_SPEED -> Triple(3 * 60_000L, 150, 1200)
            AutoSelectStrategy.FEWER_SWITCHES -> Triple(15 * 60_000L, 350, 3000)
            else -> Triple(PENALTY_WINDOW_MS, PENALTY_PER_FAILURE_MS, MAX_PENALTY_MS)
        }
        val elapsed = (nowMs - rec.lastFailedAtMs).coerceAtLeast(0L)
        if (elapsed >= windowMs) return 0
        val decayRatio = 1.0 - (elapsed.toDouble() / windowMs.toDouble())
        val raw = rec.consecutiveFailures * perFailMs * decayRatio
        return raw.toInt().coerceIn(0, maxPenalty)
    }

    /**
     * Hiddify-style composite score combining measured latency and decaying stability penalty.
     */
    fun effectiveScoreMs(
        profile: VpnProfile,
        rules: AutoSelectConfig,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (profile.lastPingMs <= 0) return Int.MAX_VALUE
        val penalty = penaltyMs(profile.id, rules, nowMs)
        return (profile.lastPingMs.toLong() + penalty.toLong()).coerceAtMost(65_000L).toInt()
    }

    /**
     * Throughput score in Kbps adjusted by anti-flap stability penalty for recently dropped/failed nodes.
     */
    fun effectiveSpeedKbps(
        profile: VpnProfile,
        rules: AutoSelectConfig,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (profile.lastSpeedKbps <= 0) return 0
        if (!rules.antiFlapPenalty || profile.id.isBlank()) return profile.lastSpeedKbps
        val penalty = penaltyMs(profile.id, rules, nowMs)
        if (penalty <= 0) return profile.lastSpeedKbps
        val fraction = (penalty.toDouble() / 1200.0).coerceIn(0.0, 1.0)
        val multiplier = 1.0 - (0.75 * fraction)
        return (profile.lastSpeedKbps * multiplier).toInt().coerceAtLeast(1)
    }

    fun isFresh(
        profileId: String,
        ttlSec: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val rec = records[profileId] ?: return false
        if (rec.lastTestedAtMs <= 0L) return false
        if (ttlSec <= 0) return true
        return (nowMs - rec.lastTestedAtMs) <= ttlSec * 1000L
    }

    fun isSpeedFresh(
        profileId: String,
        ttlSec: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val rec = records[profileId] ?: return false
        if (rec.lastSpeedTestedAtMs <= 0L || rec.lastSpeedKbps <= 0) return false
        if (ttlSec <= 0) return true
        return (nowMs - rec.lastSpeedTestedAtMs) <= ttlSec * 1000L
    }

    /**
     * Returns true when connecting in an auto mode should trigger a fresh Hiddify probe pass:
     * either no node has ever been measured (or speed-tested under [AutoSelectStrategy.MAX_SPEED]),
     * or all measured caches have expired past `pingTtlSec`.
     */
    fun needsFreshProbe(
        profiles: List<VpnProfile>,
        settings: TunnelSettings,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val rules = settings.autoSelectConfig
        if (!rules.autoProbeOnConnect) return false
        if (settings.selectionModeEnum == SelectionMode.MANUAL) return false
        if (profiles.size <= 1) return false

        val eligible = LatencyProber.filterAutoCandidates(profiles, rules)
        val ttlSec = rules.sanitizedPingTtlSec()

        if (rules.strategyEnum == AutoSelectStrategy.MAX_SPEED && rules.realProxyUrlTest) {
            if (eligible.none { it.lastSpeedKbps > 0 }) return true
            if (ttlSec <= 0) return false
            return eligible.none { it.lastSpeedKbps > 0 && isSpeedFresh(it.id, ttlSec, nowMs) }
        }

        if (eligible.none { it.lastPingMs > 0 }) return true
        if (ttlSec <= 0) return false
        return eligible.none { it.lastPingMs > 0 && isFresh(it.id, ttlSec, nowMs) }
    }

    /**
     * Identifies informational banner/traffic/expire rows or bogus localhost endpoints common in
     * provider subscription payloads so auto-select does not latch onto fake "2 ms" status entries.
     */
    fun isNoiseNode(profile: VpnProfile): Boolean {
        val addr = profile.address.trim().lowercase()
        if (addr.isNotEmpty() && addr in LOOPBACK_OR_INVALID_HOSTS) return true
        val nameLower = profile.name.trim().lowercase()
        if (nameLower.isEmpty()) return false
        if (NOISE_WORD_TOKENS.any { token -> nameLower.contains(token) }) return true
        if (NOISE_WORD_REGEX.containsMatchIn(nameLower)) return true
        return false
    }

    fun clear() {
        records.clear()
    }
}
