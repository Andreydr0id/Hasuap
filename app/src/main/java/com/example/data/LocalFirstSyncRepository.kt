package com.example.data

import com.example.core.LiveLogBuffer
import com.example.model.ProxySpeedResult
import com.example.model.RoutingRule
import com.example.model.Subscription
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Remote persistence mirror backed by Cloud Firestore in production and fakes in JVM tests.
 */
interface CloudVaultMirror {
    suspend fun ensureUserDocument(): Result<Unit>
    suspend fun fetchSnapshot(): Result<LocalVaultSnapshot>
    suspend fun overwriteSnapshot(snapshot: LocalVaultSnapshot): Result<Unit>
    suspend fun clearAllUserData(): Result<Unit>
}

/**
 * Local-first, local-wins synchronization wrapper over [LocalVaultRepository].
 *
 * All UI observation streams delegate exclusively to [local], and every mutation writes to
 * [local] immediately so slow networks, VPN tunnel transitions, offline mode, or server-side
 * failures can never block actions or revert user selections back to remote values.
 *
 * Remote Firestore is treated strictly as a mirrored backup that local data overwrites. A
 * one-time read from remote occurs only for uninitialized sections of a clean local vault
 * (such as upgrading an already signed-in device from cloud-only mode), and is discarded if
 * any local mutation occurs while the fetch is in flight.
 */
class LocalFirstSyncRepository(
    private val local: LocalVaultRepository,
    private val remote: CloudVaultMirror,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDebounceMs: Long = 250L,
    private val pingDebounceMs: Long = 900L,
    private val networkTimeoutMs: Long = 15_000L
) : HasuapDataRepository {

    private val localMutationSeq = AtomicLong(0L)
    private val syncDirty = AtomicBoolean(false)
    private val syncMutex = Mutex()
    private val jobLock = Any()
    private var syncJob: Job? = null

    private val _hasPendingSync = MutableStateFlow(false)
    val hasPendingSync: StateFlow<Boolean> = _hasPendingSync.asStateFlow()

    override suspend fun ensureUserDocument(): Result<Unit> = withContext(ioDispatcher) {
        val result = syncMutex.withLock {
            val ensureResult = runWithTimeout("ensureUserDocument") { remote.ensureUserDocument() }
            if (ensureResult.isFailure) {
                val snap = local.currentSnapshot()
                if (snap.hasData || snap.explicitlyCleared) {
                    _hasPendingSync.value = true
                }
                LiveLogBuffer.w("Sync", "Cloud profile check deferred: ${ensureResult.exceptionOrNull()?.message}")
                return@withLock ensureResult
            }

            val seqBefore = localMutationSeq.get()
            val localSnap = local.reloadFromDisk()
            val needsSettingsBootstrap = !localSnap.explicitlyCleared && !localSnap.hasCustomSettings
            val needsCollectionsBootstrap = !localSnap.explicitlyCleared &&
                !localSnap.hasCollectionsInitialized &&
                localSnap.profiles.isEmpty() &&
                localSnap.subscriptions.isEmpty() &&
                localSnap.routingRules.isEmpty()

            if (needsSettingsBootstrap || needsCollectionsBootstrap) {
                val fetched = runWithTimeout("fetchSnapshot") { remote.fetchSnapshot() }
                fetched.onSuccess { remoteSnap ->
                    if (localMutationSeq.get() == seqBefore) {
                        local.seedFromRemoteIfEmpty(remoteSnap)
                    } else {
                        LiveLogBuffer.i("Sync", "Discarded initial cloud snapshot because local state changed")
                    }
                }.onFailure { err ->
                    LiveLogBuffer.w("Sync", "Initial cloud fetch skipped: ${err.message}")
                }
            }

            val authoritative = local.currentSnapshot()
            val shouldPush = authoritative.explicitlyCleared ||
                authoritative.hasCustomSettings ||
                authoritative.hasCollectionsInitialized ||
                authoritative.hasData

            if (!shouldPush) {
                _hasPendingSync.value = false
                return@withLock Result.success(Unit)
            }

            pushSnapshotLocked(authoritative)
        }

        if (syncDirty.get()) {
            scheduleCloudPush(0L)
        }
        result
    }

    /**
     * Immediately pushes the authoritative local vault to the cloud, overwriting remote data.
     */
    suspend fun forcePushNow(): Result<Unit> = withContext(ioDispatcher) {
        syncDirty.set(false)
        syncMutex.withLock {
            val ensureResult = runWithTimeout("ensureUserDocument") { remote.ensureUserDocument() }
            if (ensureResult.isFailure) {
                _hasPendingSync.value = true
                return@withLock ensureResult
            }
            pushSnapshotLocked(local.reloadFromDisk())
        }
    }

    // Observe local vault exclusively so incoming network snapshots never override local choices.
    override fun observeProfiles(): Flow<List<VpnProfile>> = local.observeProfiles()
    override fun observeSubscriptions(): Flow<List<Subscription>> = local.observeSubscriptions()
    override fun observeRoutingRules(): Flow<List<RoutingRule>> = local.observeRoutingRules()
    override fun observeTunnelSettings(): Flow<TunnelSettings> = local.observeTunnelSettings()

    override suspend fun addProfile(profile: VpnProfile): Result<String> =
        mutateLocalAndPush { local.addProfile(profile) }

    override suspend fun addProfilesBatch(profiles: List<VpnProfile>): Result<Int> =
        mutateLocalAndPush { local.addProfilesBatch(profiles) }

    override suspend fun updateProfile(profile: VpnProfile): Result<Unit> =
        mutateLocalAndPush { local.updateProfile(profile) }

    override suspend fun updateProfilePing(profileId: String, pingMs: Int): Result<Unit> =
        mutateLocalAndPush(debounceMs = pingDebounceMs) { local.updateProfilePing(profileId, pingMs) }

    override suspend fun updateProfilePingsBatch(pings: Map<String, Int>): Result<Unit> =
        mutateLocalAndPush(debounceMs = pingDebounceMs) { local.updateProfilePingsBatch(pings) }

    override suspend fun updateProfileSpeed(profileId: String, pingMs: Int, speedKbps: Int): Result<Unit> =
        mutateLocalAndPush(debounceMs = pingDebounceMs) { local.updateProfileSpeed(profileId, pingMs, speedKbps) }

    override suspend fun updateProfileSpeedsBatch(results: Map<String, ProxySpeedResult>): Result<Unit> =
        mutateLocalAndPush(debounceMs = pingDebounceMs) { local.updateProfileSpeedsBatch(results) }

    override suspend fun toggleFavorite(profileId: String, favorite: Boolean): Result<Unit> =
        mutateLocalAndPush { local.toggleFavorite(profileId, favorite) }

    override suspend fun setLowPriority(profileId: String, lowPriority: Boolean): Result<Unit> =
        mutateLocalAndPush { local.setLowPriority(profileId, lowPriority) }

    override suspend fun deleteProfile(profileId: String): Result<Unit> =
        mutateLocalAndPush { local.deleteProfile(profileId) }

    override suspend fun replaceProfilesForSubscription(
        subscriptionId: String,
        newProfiles: List<VpnProfile>
    ): Result<Int> =
        mutateLocalAndPush { local.replaceProfilesForSubscription(subscriptionId, newProfiles) }

    override suspend fun deleteAllProfiles(): Result<Unit> =
        mutateLocalAndPush { local.deleteAllProfiles() }

    override suspend fun addSubscription(sub: Subscription): Result<String> =
        mutateLocalAndPush { local.addSubscription(sub) }

    override suspend fun updateSubscription(sub: Subscription): Result<Unit> =
        mutateLocalAndPush { local.updateSubscription(sub) }

    override suspend fun setSubscriptionEnabled(subscriptionId: String, enabled: Boolean): Result<Unit> =
        mutateLocalAndPush { local.setSubscriptionEnabled(subscriptionId, enabled) }

    override suspend fun updateSubscriptionTelemetry(sub: Subscription): Result<Unit> =
        mutateLocalAndPush { local.updateSubscriptionTelemetry(sub) }

    override suspend fun deleteSubscriptionAndNodes(subscriptionId: String): Result<Unit> =
        mutateLocalAndPush { local.deleteSubscriptionAndNodes(subscriptionId) }

    override suspend fun addRoutingRule(rule: RoutingRule): Result<String> =
        mutateLocalAndPush { local.addRoutingRule(rule) }

    override suspend fun toggleRoutingRule(ruleId: String, enabled: Boolean): Result<Unit> =
        mutateLocalAndPush { local.toggleRoutingRule(ruleId, enabled) }

    override suspend fun deleteRoutingRule(ruleId: String): Result<Unit> =
        mutateLocalAndPush { local.deleteRoutingRule(ruleId) }

    override suspend fun saveTunnelSettings(settings: TunnelSettings): Result<Unit> =
        mutateLocalAndPush { local.saveTunnelSettings(settings) }

    override suspend fun clearAllUserData(): Result<Unit> =
        mutateLocalAndPush { local.clearAllUserData() }

    private suspend fun <T> mutateLocalAndPush(
        debounceMs: Long = defaultDebounceMs,
        mutation: suspend () -> Result<T>
    ): Result<T> {
        localMutationSeq.incrementAndGet()
        val result = mutation()
        if (result.isSuccess) {
            _hasPendingSync.value = true
            scheduleCloudPush(debounceMs)
        }
        return result
    }

    private fun scheduleCloudPush(debounceMs: Long) {
        syncDirty.set(true)
        synchronized(jobLock) {
            if (syncJob?.isActive == true) return
            syncJob = scope.launch(ioDispatcher) {
                var waitMs = debounceMs
                while (true) {
                    if (waitMs > 0L) delay(waitMs)
                    waitMs = 0L
                    var pushFailed = false
                    while (syncDirty.getAndSet(false)) {
                        val pushResult = syncMutex.withLock {
                            pushSnapshotLocked(local.currentSnapshot())
                        }
                        if (pushResult.isFailure) {
                            pushFailed = true
                            break
                        }
                    }
                    synchronized(jobLock) {
                        if (pushFailed || !syncDirty.get()) {
                            syncJob = null
                            return@launch
                        }
                    }
                }
            }
        }
    }

    private suspend fun pushSnapshotLocked(snapshot: LocalVaultSnapshot): Result<Unit> {
        val result = if (snapshot.explicitlyCleared) {
            runWithTimeout("clearAllUserData") { remote.clearAllUserData() }
        } else {
            runWithTimeout("overwriteSnapshot") { remote.overwriteSnapshot(snapshot) }
        }
        if (result.isSuccess) {
            _hasPendingSync.value = false
        } else {
            _hasPendingSync.value = true
            LiveLogBuffer.w("Sync", "Cloud push pending (local kept): ${result.exceptionOrNull()?.message}")
        }
        return result
    }

    private suspend fun <T> runWithTimeout(
        label: String,
        block: suspend () -> Result<T>
    ): Result<T> = try {
        withTimeoutOrNull(networkTimeoutMs) { block() }
            ?: Result.failure(TimeoutException("$label timed out after ${networkTimeoutMs}ms"))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
