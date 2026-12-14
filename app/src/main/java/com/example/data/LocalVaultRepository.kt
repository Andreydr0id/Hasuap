package com.example.data

import android.content.Context
import android.util.Log
import com.example.core.UriParser
import com.example.model.AutoSelectConfig
import com.example.model.ProxySpeedResult
import com.example.model.RoutingFlags
import com.example.model.RoutingRule
import com.example.model.Subscription
import com.example.model.TlsTricksConfig
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class LocalVaultSnapshot(
    val profiles: List<VpnProfile> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val routingRules: List<RoutingRule> = emptyList(),
    val settings: TunnelSettings = TunnelSettings(),
    val hasCustomSettings: Boolean = false,
    val hasCollectionsInitialized: Boolean = false,
    val explicitlyCleared: Boolean = false
) {
    val hasData: Boolean
        get() = !explicitlyCleared &&
            (profiles.isNotEmpty() || subscriptions.isNotEmpty() || routingRules.isNotEmpty() || hasCustomSettings)
}

/**
 * Local-first JSON vault stored in app-private [Context.getFilesDir]. Acts as the
 * authoritative source of truth both offline and when signed in with Google so remote
 * cloud state can never overwrite local choices.
 */
class LocalVaultRepository private constructor(vaultDir: File) : HasuapDataRepository {

    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val vaultFile: File = File(vaultDir, "hasuap_local_vault.json")
    private val tmpFile: File = File(vaultDir, "hasuap_local_vault.json.tmp")
    private val mutex = Mutex()

    private val state = MutableStateFlow(loadFromDisk())

    fun currentSnapshot(): LocalVaultSnapshot = state.value

    suspend fun reloadFromDisk(): LocalVaultSnapshot = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = loadFromDisk()
            state.value = loaded
            loaded
        }
    }

    fun hasLocalData(): Boolean = state.value.hasData

    override suspend fun ensureUserDocument(): Result<Unit> = Result.success(Unit)

    override fun observeProfiles(): Flow<List<VpnProfile>> = state.map { it.profiles }

    override fun observeSubscriptions(): Flow<List<Subscription>> = state.map { it.subscriptions }

    override fun observeRoutingRules(): Flow<List<RoutingRule>> =
        state.map { it.routingRules.sortedBy { r -> r.priority } }

    override fun observeTunnelSettings(): Flow<TunnelSettings> = state.map { it.settings }

    private suspend fun <T> mutate(
        marksCollectionsInitialized: Boolean = true,
        block: (LocalVaultSnapshot) -> Pair<LocalVaultSnapshot, T>
    ): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                mutex.withLock {
                    val current = state.value
                    val (rawUpdated, result) = block(current)
                    val updated = rawUpdated.copy(
                        hasCollectionsInitialized = rawUpdated.hasCollectionsInitialized || marksCollectionsInitialized,
                        explicitlyCleared = false
                    )
                    writeToDisk(updated)
                    state.value = updated
                    Result.success(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Populates only uninitialized portions of the local vault from a one-time cloud fetch
     * (for fresh installs or accounts upgrading from cloud-only storage). Existing local
     * settings, existing/modified local collections, and explicitly cleared vaults are never
     * overwritten.
     */
    suspend fun seedFromRemoteIfEmpty(remote: LocalVaultSnapshot): LocalVaultSnapshot =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val current = state.value
                if (current.explicitlyCleared) return@withLock current

                val adoptSettings = !current.hasCustomSettings && remote.hasCustomSettings
                val remoteHasCollections = remote.profiles.isNotEmpty() ||
                    remote.subscriptions.isNotEmpty() ||
                    remote.routingRules.isNotEmpty()
                val adoptCollections = !current.hasCollectionsInitialized &&
                    current.profiles.isEmpty() &&
                    current.subscriptions.isEmpty() &&
                    current.routingRules.isEmpty() &&
                    remoteHasCollections

                if (!adoptSettings && !adoptCollections) return@withLock current

                val subIdMap = mutableMapOf<String, String>()
                val normalizedSubs = if (adoptCollections) {
                    remote.subscriptions
                        .filter { it.url.trim().length >= 8 }
                        .map { s ->
                            val cleanId = sanitizeId(s.id)
                            if (s.id.isNotBlank()) subIdMap[s.id] = cleanId
                            s.copy(
                                id = cleanId,
                                name = s.name.trim().ifEmpty { "Subscription" }.take(160),
                                url = s.url.trim().take(2048),
                                autoUpdateHours = s.autoUpdateHours.coerceIn(0, 720),
                                webPageUrl = s.webPageUrl.trim().take(2048)
                            )
                        }
                } else {
                    current.subscriptions
                }
                val normalizedProfiles = if (adoptCollections) {
                    remote.profiles
                        .filter { it.address.isNotBlank() && it.port in 1..65535 }
                        .map { p ->
                            val mappedSub = p.subscriptionId?.takeIf { it.isNotBlank() }?.let { subIdMap[it] ?: it }
                            normalizeProfile(p.copy(subscriptionId = mappedSub), sanitizeId(p.id))
                        }
                } else {
                    current.profiles
                }
                val normalizedRules = if (adoptCollections) {
                    remote.routingRules
                        .filter { it.pattern.isNotBlank() }
                        .map { r ->
                            r.copy(
                                id = sanitizeId(r.id),
                                label = r.label.trim().ifEmpty { r.pattern.trim() }.take(120),
                                pattern = r.pattern.trim().take(255),
                                priority = r.priority.coerceIn(0, 10000)
                            )
                        }
                } else {
                    current.routingRules
                }

                val merged = current.copy(
                    profiles = normalizedProfiles,
                    subscriptions = normalizedSubs,
                    routingRules = normalizedRules,
                    settings = if (adoptSettings) remote.settings else current.settings,
                    hasCustomSettings = current.hasCustomSettings || adoptSettings,
                    hasCollectionsInitialized = current.hasCollectionsInitialized || adoptCollections,
                    explicitlyCleared = false
                )
                writeToDisk(merged)
                state.value = merged
                merged
            }
        }

    private fun sanitizeId(raw: String): String =
        raw.takeIf { VALID_ID_REGEX.matches(it) } ?: newId()

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)

    override suspend fun addProfile(profile: VpnProfile): Result<String> = mutate { snap ->
        require(profile.address.isNotBlank()) { "Address is required" }
        require(profile.port in 1..65535) { "Port must be 1..65535" }
        val id = newId()
        val normalized = normalizeProfile(profile, id)
        snap.copy(profiles = snap.profiles + normalized) to id
    }

    override suspend fun addProfilesBatch(profiles: List<VpnProfile>): Result<Int> = mutate { snap ->
        val valid = profiles.filter { it.address.isNotBlank() && it.port in 1..65535 }
        if (valid.isEmpty()) return@mutate snap to 0
        val created = valid.map { normalizeProfile(it, newId()) }
        snap.copy(profiles = snap.profiles + created) to created.size
    }

    override suspend fun updateProfile(profile: VpnProfile): Result<Unit> = mutate { snap ->
        require(profile.id.isNotBlank()) { "Profile ID required for update" }
        require(profile.address.isNotBlank()) { "Address is required" }
        val updatedProfile = profile.copy(
            name = profile.name.trim().ifEmpty { "${profile.address.trim()}:${profile.port}" }.take(160),
            address = profile.address.trim().take(255),
            port = profile.port.coerceIn(1, 65535),
            rawUri = UriParser.buildUri(profile).take(4096)
        )
        snap.copy(
            profiles = snap.profiles.map { if (it.id == profile.id) updatedProfile else it }
        ) to Unit
    }

    override suspend fun updateProfilePing(profileId: String, pingMs: Int): Result<Unit> = mutate { snap ->
        if (profileId.isBlank()) return@mutate snap to Unit
        val clamped = pingMs.coerceIn(-2, 60000)
        snap.copy(
            profiles = snap.profiles.map { if (it.id == profileId) it.copy(lastPingMs = clamped) else it }
        ) to Unit
    }

    override suspend fun updateProfilePingsBatch(pings: Map<String, Int>): Result<Unit> = mutate { snap ->
        if (pings.isEmpty()) return@mutate snap to Unit
        snap.copy(
            profiles = snap.profiles.map { p ->
                val ms = pings[p.id]
                if (ms != null) p.copy(lastPingMs = ms.coerceIn(-2, 60000)) else p
            }
        ) to Unit
    }

    override suspend fun updateProfileSpeed(
        profileId: String,
        pingMs: Int,
        speedKbps: Int
    ): Result<Unit> = mutate { snap ->
        if (profileId.isBlank()) return@mutate snap to Unit
        val clampedSpeed = speedKbps.coerceIn(-2, 5_000_000)
        snap.copy(
            profiles = snap.profiles.map { p ->
                if (p.id == profileId) {
                    p.copy(
                        lastPingMs = if (pingMs != -1) pingMs.coerceIn(-2, 60000) else p.lastPingMs,
                        lastSpeedKbps = if (clampedSpeed != -1) clampedSpeed else p.lastSpeedKbps
                    )
                } else p
            }
        ) to Unit
    }

    override suspend fun updateProfileSpeedsBatch(
        results: Map<String, ProxySpeedResult>
    ): Result<Unit> = mutate { snap ->
        if (results.isEmpty()) return@mutate snap to Unit
        snap.copy(
            profiles = snap.profiles.map { p ->
                val res = results[p.id]
                if (res != null) {
                    val nextPing = if (res.pingMs != -1) res.pingMs.coerceIn(-2, 60000) else p.lastPingMs
                    val clampedSpeed = res.speedKbps.coerceIn(-2, 5_000_000)
                    val nextSpeed = if (clampedSpeed != -1) clampedSpeed else p.lastSpeedKbps
                    p.copy(lastPingMs = nextPing, lastSpeedKbps = nextSpeed)
                } else p
            }
        ) to Unit
    }

    override suspend fun toggleFavorite(profileId: String, favorite: Boolean): Result<Unit> = mutate { snap ->
        require(profileId.isNotBlank())
        snap.copy(
            profiles = snap.profiles.map {
                if (it.id == profileId) {
                    it.copy(
                        favorite = favorite,
                        lowPriority = if (favorite) false else it.lowPriority
                    )
                } else it
            }
        ) to Unit
    }

    override suspend fun setLowPriority(profileId: String, lowPriority: Boolean): Result<Unit> = mutate { snap ->
        require(profileId.isNotBlank())
        snap.copy(
            profiles = snap.profiles.map {
                if (it.id == profileId) {
                    it.copy(
                        lowPriority = lowPriority,
                        favorite = if (lowPriority) false else it.favorite
                    )
                } else it
            }
        ) to Unit
    }

    override suspend fun deleteProfile(profileId: String): Result<Unit> = mutate { snap ->
        snap.copy(profiles = snap.profiles.filterNot { it.id == profileId }) to Unit
    }

    override suspend fun replaceProfilesForSubscription(
        subscriptionId: String,
        newProfiles: List<VpnProfile>
    ): Result<Int> = mutate { snap ->
        val kept = snap.profiles.filterNot { it.subscriptionId == subscriptionId }
        val added = newProfiles
            .filter { it.address.isNotBlank() && it.port in 1..65535 }
            .map { normalizeProfile(it.copy(subscriptionId = subscriptionId), newId()) }
        snap.copy(profiles = kept + added) to added.size
    }

    override suspend fun deleteAllProfiles(): Result<Unit> = mutate { snap ->
        snap.copy(profiles = emptyList()) to Unit
    }

    override suspend fun addSubscription(sub: Subscription): Result<String> = mutate { snap ->
        require(sub.url.trim().length >= 8) { "Valid subscription URL required" }
        val id = newId()
        val clean = sub.copy(
            id = id,
            name = sub.name.trim().ifEmpty { "Subscription" }.take(160),
            url = sub.url.trim().take(2048),
            autoUpdateHours = sub.autoUpdateHours.coerceIn(0, 720),
            webPageUrl = sub.webPageUrl.trim().take(2048)
        )
        snap.copy(subscriptions = snap.subscriptions + clean) to id
    }

    override suspend fun updateSubscription(sub: Subscription): Result<Unit> = mutate { snap ->
        require(sub.id.isNotBlank())
        require(sub.url.trim().length >= 8) { "Valid subscription URL required" }
        snap.copy(
            subscriptions = snap.subscriptions.map { existing ->
                if (existing.id == sub.id) {
                    existing.copy(
                        name = sub.name.trim().ifEmpty { "Subscription" }.take(160),
                        url = sub.url.trim().take(2048),
                        autoUpdateHours = sub.autoUpdateHours.coerceIn(0, 720),
                        enabled = sub.enabled,
                        webPageUrl = sub.webPageUrl.trim().take(2048)
                    )
                } else existing
            }
        ) to Unit
    }

    override suspend fun setSubscriptionEnabled(subscriptionId: String, enabled: Boolean): Result<Unit> =
        mutate { snap ->
            require(subscriptionId.isNotBlank())
            snap.copy(
                subscriptions = snap.subscriptions.map { existing ->
                    if (existing.id == subscriptionId) existing.copy(enabled = enabled) else existing
                }
            ) to Unit
        }

    override suspend fun updateSubscriptionTelemetry(sub: Subscription): Result<Unit> = mutate { snap ->
        require(sub.id.isNotBlank())
        snap.copy(
            subscriptions = snap.subscriptions.map { existing ->
                if (existing.id == sub.id) {
                    existing.copy(
                        uploadBytes = sub.uploadBytes.coerceAtLeast(0L),
                        downloadBytes = sub.downloadBytes.coerceAtLeast(0L),
                        totalBytes = sub.totalBytes.coerceAtLeast(0L),
                        expireEpochSec = sub.expireEpochSec.coerceAtLeast(0L),
                        nodeCount = sub.nodeCount.coerceIn(0, 5000),
                        lastUpdatedEpochSec = sub.lastUpdatedEpochSec.coerceAtLeast(0L),
                        webPageUrl = sub.webPageUrl.trim().ifBlank { existing.webPageUrl }.take(2048)
                    )
                } else existing
            }
        ) to Unit
    }

    override suspend fun deleteSubscriptionAndNodes(subscriptionId: String): Result<Unit> = mutate { snap ->
        snap.copy(
            profiles = snap.profiles.filterNot { it.subscriptionId == subscriptionId },
            subscriptions = snap.subscriptions.filterNot { it.id == subscriptionId }
        ) to Unit
    }

    override suspend fun addRoutingRule(rule: RoutingRule): Result<String> = mutate { snap ->
        require(rule.pattern.isNotBlank()) { "Pattern is required" }
        val id = newId()
        val clean = rule.copy(
            id = id,
            label = rule.label.trim().ifEmpty { rule.pattern.trim() }.take(120),
            pattern = rule.pattern.trim().take(255),
            priority = rule.priority.coerceIn(0, 10000)
        )
        snap.copy(routingRules = snap.routingRules + clean) to id
    }

    override suspend fun toggleRoutingRule(ruleId: String, enabled: Boolean): Result<Unit> = mutate { snap ->
        snap.copy(
            routingRules = snap.routingRules.map { if (it.id == ruleId) it.copy(enabled = enabled) else it }
        ) to Unit
    }

    override suspend fun deleteRoutingRule(ruleId: String): Result<Unit> = mutate { snap ->
        snap.copy(routingRules = snap.routingRules.filterNot { it.id == ruleId }) to Unit
    }

    override suspend fun saveTunnelSettings(settings: TunnelSettings): Result<Unit> =
        mutate(marksCollectionsInitialized = false) { snap ->
            snap.copy(settings = settings, hasCustomSettings = true) to Unit
        }

    override suspend fun clearAllUserData(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutex.withLock {
                val cleared = LocalVaultSnapshot(
                    hasCustomSettings = true,
                    hasCollectionsInitialized = true,
                    explicitlyCleared = true
                )
                writeToDisk(cleared)
                state.value = cleared
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun normalizeProfile(p: VpnProfile, id: String): VpnProfile {
        val clean = p.copy(
            id = id,
            name = p.name.trim().ifEmpty { "${p.address.trim()}:${p.port}" }.take(160),
            address = p.address.trim().take(255),
            port = p.port.coerceIn(1, 65535),
            lastPingMs = p.lastPingMs.coerceIn(-2, 60000),
            lastSpeedKbps = p.lastSpeedKbps.coerceIn(-2, 5_000_000)
        )
        return if (clean.rawUri.isBlank()) clean.copy(rawUri = UriParser.buildUri(clean).take(4096)) else clean
    }

    private fun loadFromDisk(): LocalVaultSnapshot {
        if (!vaultFile.exists()) return LocalVaultSnapshot()
        if (vaultFile.length() > MAX_VAULT_BYTES) {
            Log.w("LocalVault", "Vault file exceeds size limit (${vaultFile.length()} bytes), using empty state")
            return LocalVaultSnapshot()
        }
        return runCatching {
            val root = JSONObject(vaultFile.readText(Charsets.UTF_8))
            val profiles = parseProfiles(root.optJSONArray("profiles"))
            val subs = parseSubscriptions(root.optJSONArray("subscriptions"))
            val rules = parseRules(root.optJSONArray("routingRules"))
            val settingsObj = root.optJSONObject("settings")
            val settings = settingsObj?.let { runCatching { parseSettings(it) }.getOrNull() } ?: TunnelSettings()
            val hasCustom = root.optBoolean("hasCustomSettings", settingsObj != null)
            val hasCollections = root.optBoolean(
                "hasCollectionsInitialized",
                profiles.isNotEmpty() || subs.isNotEmpty() || rules.isNotEmpty()
            )
            val explicitlyCleared = root.optBoolean("explicitlyCleared", false)
            LocalVaultSnapshot(
                profiles = profiles,
                subscriptions = subs,
                routingRules = rules,
                settings = settings,
                hasCustomSettings = hasCustom,
                hasCollectionsInitialized = hasCollections,
                explicitlyCleared = explicitlyCleared
            )
        }.getOrElse { err ->
            Log.w("LocalVault", "Failed to read local vault, using empty state: ${err.message}")
            LocalVaultSnapshot()
        }
    }

    private fun writeToDisk(snap: LocalVaultSnapshot) {
        vaultFile.parentFile?.mkdirs()
        val root = JSONObject().apply {
            put("version", 2)
            put("hasCustomSettings", snap.hasCustomSettings)
            put("hasCollectionsInitialized", snap.hasCollectionsInitialized)
            put("explicitlyCleared", snap.explicitlyCleared)
            put("profiles", JSONArray().apply { snap.profiles.forEach { put(serializeProfile(it)) } })
            put("subscriptions", JSONArray().apply { snap.subscriptions.forEach { put(serializeSubscription(it)) } })
            put("routingRules", JSONArray().apply { snap.routingRules.forEach { put(serializeRule(it)) } })
            put("settings", serializeSettings(snap.settings))
        }
        val payload = root.toString()
        tmpFile.writeText(payload, Charsets.UTF_8)
        if (!tmpFile.renameTo(vaultFile)) {
            vaultFile.writeText(payload, Charsets.UTF_8)
            tmpFile.delete()
        }
    }

    companion object {
        private const val MAX_VAULT_BYTES = 16L * 1024L * 1024L
        internal val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")

        fun inDirectory(dir: File): LocalVaultRepository = LocalVaultRepository(dir)
    }

    private fun serializeProfile(p: VpnProfile): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("protocol", p.protocol)
        put("address", p.address)
        put("port", p.port)
        put("uuid", p.uuid)
        put("flow", p.flow)
        put("security", p.security)
        put("sni", p.sni)
        put("fingerprint", p.fingerprint)
        put("publicKey", p.publicKey)
        put("shortId", p.shortId)
        put("spiderX", p.spiderX)
        put("transport", p.transport)
        put("transportPath", p.transportPath)
        put("transportHost", p.transportHost)
        put("serviceName", p.serviceName)
        put("alpn", p.alpn)
        put("allowInsecure", p.allowInsecure)
        p.extraParams?.takeIf { it.isNotEmpty() }?.let { put("extraParams", JSONObject(it)) }
        p.subscriptionId?.takeIf { it.isNotBlank() }?.let { put("subscriptionId", it) }
        put("rawUri", p.rawUri)
        put("favorite", p.favorite)
        put("lowPriority", p.lowPriority)
        put("lastPingMs", p.lastPingMs)
        put("lastSpeedKbps", p.lastSpeedKbps)
    }

    private fun parseProfiles(arr: JSONArray?): List<VpnProfile> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val addr = o.optString("address")
                if (addr.isBlank()) return@mapNotNull null
                val extraObj = o.optJSONObject("extraParams")
                val extra = extraObj?.let { eo ->
                    buildMap<String, String> {
                        val keys = eo.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            put(k, eo.optString(k))
                        }
                    }.takeIf { it.isNotEmpty() }
                }
                VpnProfile(
                    id = o.optString("id").ifBlank { newId() },
                    name = o.optString("name"),
                    protocol = o.optString("protocol", "vless"),
                    address = addr,
                    port = o.optInt("port", 443).coerceIn(1, 65535),
                    uuid = o.optString("uuid"),
                    flow = o.optString("flow"),
                    security = o.optString("security", "none"),
                    sni = o.optString("sni"),
                    fingerprint = o.optString("fingerprint", "chrome"),
                    publicKey = o.optString("publicKey"),
                    shortId = o.optString("shortId"),
                    spiderX = o.optString("spiderX"),
                    transport = o.optString("transport", "tcp"),
                    transportPath = o.optString("transportPath"),
                    transportHost = o.optString("transportHost"),
                    serviceName = o.optString("serviceName"),
                    alpn = o.optString("alpn"),
                    allowInsecure = o.optBoolean("allowInsecure", false),
                    extraParams = extra,
                    subscriptionId = o.optString("subscriptionId").takeIf { it.isNotBlank() },
                    rawUri = o.optString("rawUri"),
                    favorite = o.optBoolean("favorite", false),
                    lowPriority = o.optBoolean("lowPriority", false),
                    lastPingMs = o.optInt("lastPingMs", -1),
                    lastSpeedKbps = o.optInt("lastSpeedKbps", -1)
                )
            }.getOrNull()
        }
    }

    private fun serializeSubscription(s: Subscription): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("name", s.name)
        put("url", s.url)
        put("autoUpdateHours", s.autoUpdateHours)
        put("enabled", s.enabled)
        put("webPageUrl", s.webPageUrl)
        put("uploadBytes", s.uploadBytes)
        put("downloadBytes", s.downloadBytes)
        put("totalBytes", s.totalBytes)
        put("expireEpochSec", s.expireEpochSec)
        put("nodeCount", s.nodeCount)
        put("lastUpdatedEpochSec", s.lastUpdatedEpochSec)
    }

    private fun parseSubscriptions(arr: JSONArray?): List<Subscription> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("url")
                if (url.length < 8) return@mapNotNull null
                Subscription(
                    id = o.optString("id").ifBlank { newId() },
                    name = o.optString("name").ifBlank { "Subscription" },
                    url = url,
                    autoUpdateHours = o.optInt("autoUpdateHours", 12),
                    enabled = o.optBoolean("enabled", true),
                    webPageUrl = o.optString("webPageUrl", ""),
                    uploadBytes = o.optLong("uploadBytes", 0L),
                    downloadBytes = o.optLong("downloadBytes", 0L),
                    totalBytes = o.optLong("totalBytes", 0L),
                    expireEpochSec = o.optLong("expireEpochSec", 0L),
                    nodeCount = o.optInt("nodeCount", 0),
                    lastUpdatedEpochSec = o.optLong("lastUpdatedEpochSec", 0L)
                )
            }.getOrNull()
        }
    }

    private fun serializeRule(r: RoutingRule): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("label", r.label)
        put("matchType", r.matchType)
        put("pattern", r.pattern)
        put("action", r.action)
        put("enabled", r.enabled)
        put("priority", r.priority)
    }

    private fun parseRules(arr: JSONArray?): List<RoutingRule> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pattern = o.optString("pattern")
                if (pattern.isBlank()) return@mapNotNull null
                RoutingRule(
                    id = o.optString("id").ifBlank { newId() },
                    label = o.optString("label").ifBlank { pattern },
                    matchType = o.optString("matchType", "domain_suffix"),
                    pattern = pattern,
                    action = o.optString("action", "direct"),
                    enabled = o.optBoolean("enabled", true),
                    priority = o.optInt("priority", 100)
                )
            }.getOrNull()
        }
    }

    private fun serializeSettings(s: TunnelSettings): JSONObject = JSONObject().apply {
        put("selectionMode", s.selectionMode)
        put("activePreset", s.activePreset)
        put("urlTestEndpoint", s.urlTestEndpoint)
        put("urlTestIntervalSec", s.urlTestIntervalSec)
        put("urlTestToleranceMs", s.urlTestToleranceMs)
        put("autoSelectConfig", JSONObject(s.autoSelectConfig.toMap()))
        put("tlsConfig", JSONObject(s.tlsConfig.toMap()))
        put("warpConfig", JSONObject(s.warpConfig.toMap()))
        put("routingFlags", JSONObject(s.routingFlags.toMap()))
        put("splitTunnelMode", s.splitTunnelMode)
        put("splitTunnelPackages", JSONArray(s.splitTunnelPackages))
        put("dnsRemote", s.dnsRemote)
        put("dnsDirect", s.dnsDirect)
        put("fakeIp", s.fakeIp)
        put("tunStack", s.tunStack)
        put("mtu", s.mtu)
        put("ipv6Mode", s.ipv6Mode)
    }

    private fun parseSettings(o: JSONObject): TunnelSettings {
        val pkgArr = o.optJSONArray("splitTunnelPackages")
        val pkgs = if (pkgArr != null) {
            (0 until pkgArr.length())
                .mapNotNull { pkgArr.optString(it).takeIf(String::isNotBlank) }
                .take(300)
        } else emptyList()
        return TunnelSettings(
            selectionMode = o.optString("selectionMode", "urltest"),
            activePreset = o.optString("activePreset", "balanced"),
            urlTestEndpoint = o.optString("urlTestEndpoint", "https://www.gstatic.com/generate_204"),
            urlTestIntervalSec = o.optInt("urlTestIntervalSec", 300),
            urlTestToleranceMs = o.optInt("urlTestToleranceMs", 50),
            autoSelectConfig = AutoSelectConfig.fromMap(o.optJSONObject("autoSelectConfig")?.toKotlinMap()),
            tlsConfig = TlsTricksConfig.fromMap(o.optJSONObject("tlsConfig")?.toKotlinMap()),
            warpConfig = WarpConfig.fromMap(o.optJSONObject("warpConfig")?.toKotlinMap()),
            routingFlags = RoutingFlags.fromMap(o.optJSONObject("routingFlags")?.toKotlinMap()),
            splitTunnelMode = o.optString("splitTunnelMode", "all"),
            splitTunnelPackages = pkgs,
            dnsRemote = o.optString("dnsRemote", "https://1.1.1.1/dns-query"),
            dnsDirect = o.optString("dnsDirect", "https://dns.google/dns-query"),
            fakeIp = o.optBoolean("fakeIp", true),
            tunStack = o.optString("tunStack", "mixed"),
            mtu = o.optInt("mtu", 1400),
            ipv6Mode = o.optString("ipv6Mode", "prefer_ipv4")
        )
    }

    private fun JSONObject.toKotlinMap(): Map<String, Any?> = buildMap {
        val keys = keys()
        while (keys.hasNext()) {
            val k = keys.next()
            put(k, opt(k))
        }
    }
}
