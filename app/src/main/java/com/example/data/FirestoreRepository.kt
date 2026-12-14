package com.example.data

import android.content.Context
import com.example.R
import com.example.core.UriParser
import com.example.model.ProxySpeedResult
import com.example.model.RoutingRule
import com.example.model.Subscription
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(private val db: FirebaseFirestore) : HasuapDataRepository, CloudVaultMirror {

    // Always resolve the provisioned named database ID (never parameterless default)
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun profilesCol(uid: String) = userDoc(uid).collection("profiles")
    private fun subscriptionsCol(uid: String) = userDoc(uid).collection("subscriptions")
    private fun rulesCol(uid: String) = userDoc(uid).collection("routingRules")
    private fun settingsDoc(uid: String) = userDoc(uid).collection("settings").document("config")

    // --- User Bootstrap ---

    override suspend fun ensureUserDocument(): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val user = auth.currentUser ?: error("Not signed in")
            val uid = user.uid
            val ref = userDoc(uid)
            path = ref.path
            val snap = ref.get().await()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Hasuap User").take(120)
            val photoUrl = user.photoUrl?.toString()?.take(1000)

            if (!snap.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", displayName)
                    if (!photoUrl.isNullOrBlank()) put("photoUrl", photoUrl)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("displayName", displayName)
                    if (!photoUrl.isNullOrBlank()) put("photoUrl", photoUrl)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Real-time Observers ---

    override fun observeProfiles(): Flow<List<VpnProfile>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/profiles"
        emitAll(
            profilesCol(uid).snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                VpnProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.getOrNull()
                    }
                }
                .catch { error ->
                    logListenerErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeSubscriptions(): Flow<List<Subscription>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/subscriptions"
        emitAll(
            subscriptionsCol(uid).snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                Subscription::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.getOrNull()
                    }
                }
                .catch { error ->
                    logListenerErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeRoutingRules(): Flow<List<RoutingRule>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/routingRules"
        emitAll(
            rulesCol(uid).snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                RoutingRule::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.getOrNull()
                    }.sortedBy { it.priority }
                }
                .catch { error ->
                    logListenerErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override fun observeTunnelSettings(): Flow<TunnelSettings> = flow {
        val uid = requireUserId()
        val path = "users/$uid/settings/config"
        emitAll(
            settingsDoc(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        runCatching { TunnelSettings.fromSnapshot(snap) }.getOrDefault(TunnelSettings())
                    } else TunnelSettings()
                }
                .catch { error ->
                    logListenerErrorIfActive(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    private fun logListenerErrorIfActive(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- Profile Mutations ---

    override suspend fun addProfile(profile: VpnProfile): Result<String> {
        var path = "users/unauthenticated/profiles"
        return try {
            val uid = requireUserId()
            require(profile.address.isNotBlank()) { "Address is required" }
            require(profile.port in 1..65535) { "Port must be 1..65535" }
            val normalized = if (profile.rawUri.isBlank()) {
                profile.copy(rawUri = UriParser.buildUri(profile))
            } else profile
            val ref = profilesCol(uid).document()
            path = ref.path
            ref.set(normalized.toCreateMap()).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun addProfilesBatch(profiles: List<VpnProfile>): Result<Int> {
        var path = "users/unauthenticated/profiles"
        return try {
            val uid = requireUserId()
            val valid = profiles.filter { it.address.isNotBlank() && it.port in 1..65535 }
            if (valid.isEmpty()) return Result.success(0)
            path = "users/$uid/profiles"
            valid.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { p ->
                    val normalized = if (p.rawUri.isBlank()) p.copy(rawUri = UriParser.buildUri(p)) else p
                    val ref = profilesCol(uid).document()
                    batch.set(ref, normalized.toCreateMap())
                }
                batch.commit().await()
            }
            Result.success(valid.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProfile(profile: VpnProfile): Result<Unit> {
        var path = "users/unauthenticated/profiles/${profile.id}"
        return try {
            val uid = requireUserId()
            require(profile.id.isNotBlank()) { "Profile ID required for update" }
            require(profile.address.isNotBlank()) { "Address is required" }
            val normalized = profile.copy(rawUri = UriParser.buildUri(profile))
            val ref = profilesCol(uid).document(profile.id)
            path = ref.path
            ref.update(normalized.toUpdateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProfilePing(profileId: String, pingMs: Int): Result<Unit> {
        var path = "users/unauthenticated/profiles/$profileId"
        return try {
            val uid = requireUserId()
            if (profileId.isBlank()) return Result.success(Unit)
            val ref = profilesCol(uid).document(profileId)
            path = ref.path
            ref.update(
                mapOf(
                    "lastPingMs" to pingMs.coerceIn(-2, 60000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProfilePingsBatch(pings: Map<String, Int>): Result<Unit> {
        var path = "users/unauthenticated/profiles"
        return try {
            val uid = requireUserId()
            path = "users/$uid/profiles"
            pings.entries.filter { it.key.isNotBlank() }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (id, ms) ->
                    batch.update(
                        profilesCol(uid).document(id),
                        mapOf(
                            "lastPingMs" to ms.coerceIn(-2, 60000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProfileSpeed(
        profileId: String,
        pingMs: Int,
        speedKbps: Int
    ): Result<Unit> {
        var path = "users/unauthenticated/profiles/$profileId"
        return try {
            val uid = requireUserId()
            if (profileId.isBlank()) return Result.success(Unit)
            val ref = profilesCol(uid).document(profileId)
            path = ref.path
            val updates = buildMap<String, Any> {
                if (pingMs != -1) put("lastPingMs", pingMs.coerceIn(-2, 60000))
                val clampedSpeed = speedKbps.coerceIn(-2, 5_000_000)
                if (clampedSpeed != -1) put("lastSpeedKbps", clampedSpeed)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProfileSpeedsBatch(results: Map<String, ProxySpeedResult>): Result<Unit> {
        var path = "users/unauthenticated/profiles"
        return try {
            val uid = requireUserId()
            path = "users/$uid/profiles"
            results.entries.filter { it.key.isNotBlank() }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (id, res) ->
                    val updates = buildMap<String, Any> {
                        if (res.pingMs != -1) put("lastPingMs", res.pingMs.coerceIn(-2, 60000))
                        val clampedSpeed = res.speedKbps.coerceIn(-2, 5_000_000)
                        if (clampedSpeed != -1) put("lastSpeedKbps", clampedSpeed)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    if (updates.size > 1) {
                        batch.update(profilesCol(uid).document(id), updates)
                    }
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleFavorite(profileId: String, favorite: Boolean): Result<Unit> {
        var path = "users/unauthenticated/profiles/$profileId"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank())
            val ref = profilesCol(uid).document(profileId)
            path = ref.path
            val updates = buildMap<String, Any> {
                put("favorite", favorite)
                if (favorite) put("lowPriority", false)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun setLowPriority(profileId: String, lowPriority: Boolean): Result<Unit> {
        var path = "users/unauthenticated/profiles/$profileId"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank())
            val ref = profilesCol(uid).document(profileId)
            path = ref.path
            val updates = buildMap<String, Any> {
                put("lowPriority", lowPriority)
                if (lowPriority) put("favorite", false)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteProfile(profileId: String): Result<Unit> {
        var path = "users/unauthenticated/profiles/$profileId"
        return try {
            val uid = requireUserId()
            val ref = profilesCol(uid).document(profileId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun replaceProfilesForSubscription(
        subscriptionId: String,
        newProfiles: List<VpnProfile>
    ): Result<Int> {
        var path = "users/unauthenticated/profiles"
        return try {
            val uid = requireUserId()
            path = "users/$uid/profiles"
            val existing = profilesCol(uid)
                .whereEqualTo("subscriptionId", subscriptionId)
                .get()
                .await()
            existing.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            addProfilesBatch(newProfiles.map { it.copy(subscriptionId = subscriptionId) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteAllProfiles(): Result<Unit> {
        var path = "users/unauthenticated/profiles"
        return try {
            val uid = requireUserId()
            path = "users/$uid/profiles"
            val existing = profilesCol(uid).get().await()
            existing.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Subscriptions ---

    override suspend fun addSubscription(sub: Subscription): Result<String> {
        var path = "users/unauthenticated/subscriptions"
        return try {
            val uid = requireUserId()
            require(sub.url.trim().length >= 8) { "Valid subscription URL required" }
            val ref = subscriptionsCol(uid).document()
            path = ref.path
            ref.set(sub.toCreateMap()).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateSubscription(sub: Subscription): Result<Unit> {
        var path = "users/unauthenticated/subscriptions/${sub.id}"
        return try {
            val uid = requireUserId()
            require(sub.id.isNotBlank())
            require(sub.url.trim().length >= 8) { "Valid subscription URL required" }
            val ref = subscriptionsCol(uid).document(sub.id)
            path = ref.path
            ref.update(sub.toUpdateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun setSubscriptionEnabled(subscriptionId: String, enabled: Boolean): Result<Unit> {
        var path = "users/unauthenticated/subscriptions/$subscriptionId"
        return try {
            val uid = requireUserId()
            require(subscriptionId.isNotBlank())
            val ref = subscriptionsCol(uid).document(subscriptionId)
            path = ref.path
            ref.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateSubscriptionTelemetry(sub: Subscription): Result<Unit> {
        var path = "users/unauthenticated/subscriptions/${sub.id}"
        return try {
            val uid = requireUserId()
            require(sub.id.isNotBlank())
            val ref = subscriptionsCol(uid).document(sub.id)
            path = ref.path
            ref.update(sub.toRefreshMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteSubscriptionAndNodes(subscriptionId: String): Result<Unit> {
        var path = "users/unauthenticated/subscriptions/$subscriptionId"
        return try {
            val uid = requireUserId()
            val nodes = profilesCol(uid).whereEqualTo("subscriptionId", subscriptionId).get().await()
            nodes.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            val ref = subscriptionsCol(uid).document(subscriptionId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Routing Rules ---

    override suspend fun addRoutingRule(rule: RoutingRule): Result<String> {
        var path = "users/unauthenticated/routingRules"
        return try {
            val uid = requireUserId()
            require(rule.pattern.isNotBlank()) { "Pattern is required" }
            val ref = rulesCol(uid).document()
            path = ref.path
            ref.set(rule.toCreateMap()).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleRoutingRule(ruleId: String, enabled: Boolean): Result<Unit> {
        var path = "users/unauthenticated/routingRules/$ruleId"
        return try {
            val uid = requireUserId()
            val ref = rulesCol(uid).document(ruleId)
            path = ref.path
            ref.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteRoutingRule(ruleId: String): Result<Unit> {
        var path = "users/unauthenticated/routingRules/$ruleId"
        return try {
            val uid = requireUserId()
            val ref = rulesCol(uid).document(ruleId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Singleton Tunnel Settings ('config') ---

    override suspend fun saveTunnelSettings(settings: TunnelSettings): Result<Unit> {
        var path = "users/unauthenticated/settings/config"
        return try {
            val uid = requireUserId()
            val ref = settingsDoc(uid)
            path = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(settings.toCreateMap()).await()
            } else {
                ref.update(settings.toUpdateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Snapshot Sync (CloudVaultMirror) ---

    override suspend fun fetchSnapshot(): Result<LocalVaultSnapshot> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid/profiles"
            val profiles = profilesCol(uid).get().await().documents.mapNotNull { doc ->
                runCatching {
                    doc.toObject(
                        VpnProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }.getOrNull()
            }
            path = "users/$uid/subscriptions"
            val subscriptions = subscriptionsCol(uid).get().await().documents.mapNotNull { doc ->
                runCatching {
                    doc.toObject(
                        Subscription::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }.getOrNull()
            }
            path = "users/$uid/routingRules"
            val rules = rulesCol(uid).get().await().documents.mapNotNull { doc ->
                runCatching {
                    doc.toObject(
                        RoutingRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }.getOrNull()
            }.sortedBy { it.priority }
            path = "users/$uid/settings/config"
            val settingsSnap = settingsDoc(uid).get().await()
            val hasSettings = settingsSnap.exists()
            val settings = if (hasSettings) {
                runCatching { TunnelSettings.fromSnapshot(settingsSnap) }.getOrDefault(TunnelSettings())
            } else {
                TunnelSettings()
            }
            Result.success(
                LocalVaultSnapshot(
                    profiles = profiles,
                    subscriptions = subscriptions,
                    routingRules = rules,
                    settings = settings,
                    hasCustomSettings = hasSettings,
                    hasCollectionsInitialized = profiles.isNotEmpty() || subscriptions.isNotEmpty() || rules.isNotEmpty(),
                    explicitlyCleared = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override suspend fun overwriteSnapshot(snapshot: LocalVaultSnapshot): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            if (snapshot.hasCollectionsInitialized ||
                snapshot.profiles.isNotEmpty() ||
                snapshot.subscriptions.isNotEmpty() ||
                snapshot.routingRules.isNotEmpty()
            ) {
                path = "users/$uid/subscriptions"
                val validSubs = snapshot.subscriptions.filter {
                    LocalVaultRepository.VALID_ID_REGEX.matches(it.id) && it.url.trim().length >= 8
                }
                mirrorCollection(
                    collection = subscriptionsCol(uid),
                    items = validSubs,
                    idOf = { it.id },
                    createMapOf = { it.toCreateMap() },
                    updateMapOf = { it.toUpdateMap() }
                )

                path = "users/$uid/profiles"
                val validProfiles = snapshot.profiles.filter {
                    LocalVaultRepository.VALID_ID_REGEX.matches(it.id) &&
                        it.address.isNotBlank() &&
                        it.port in 1..65535
                }.map { p ->
                    if (p.rawUri.isBlank()) p.copy(rawUri = UriParser.buildUri(p)) else p
                }
                mirrorCollection(
                    collection = profilesCol(uid),
                    items = validProfiles,
                    idOf = { it.id },
                    createMapOf = { it.toCreateMap() },
                    updateMapOf = { it.toUpdateMap() }
                )

                path = "users/$uid/routingRules"
                val validRules = snapshot.routingRules.filter {
                    LocalVaultRepository.VALID_ID_REGEX.matches(it.id) && it.pattern.isNotBlank()
                }
                mirrorCollection(
                    collection = rulesCol(uid),
                    items = validRules,
                    idOf = { it.id },
                    createMapOf = { it.toCreateMap() },
                    updateMapOf = { it.toUpdateMap() }
                )
            }

            if (snapshot.hasCustomSettings) {
                path = "users/$uid/settings/config"
                val ref = settingsDoc(uid)
                val existing = ref.get().await()
                if (!existing.exists()) {
                    ref.set(snapshot.settings.toCreateMap()).await()
                } else if (existing.getTimestamp("createdAt") != null) {
                    ref.update(snapshot.settings.toUpdateMap()).await()
                } else {
                    ref.delete().await()
                    ref.set(snapshot.settings.toCreateMap()).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private sealed interface MirrorOp {
        data class Delete(val ref: DocumentReference) : MirrorOp
        data class Create(val ref: DocumentReference, val data: Map<String, Any>) : MirrorOp
        data class Update(val ref: DocumentReference, val data: Map<String, Any>) : MirrorOp
    }

    private suspend fun <T> mirrorCollection(
        collection: CollectionReference,
        items: List<T>,
        idOf: (T) -> String,
        createMapOf: (T) -> Map<String, Any>,
        updateMapOf: (T) -> Map<String, Any>
    ) {
        val existingDocs = collection.get().await().documents.associateBy { it.id }
        val targetIds = items.mapTo(HashSet(items.size)) { idOf(it) }
        val ops = ArrayList<MirrorOp>(existingDocs.size + items.size)

        existingDocs.forEach { (id, doc) ->
            if (id !in targetIds) {
                ops.add(MirrorOp.Delete(doc.reference))
            }
        }
        items.forEach { item ->
            val id = idOf(item)
            val ref = collection.document(id)
            val existing = existingDocs[id]
            when {
                existing == null -> ops.add(MirrorOp.Create(ref, createMapOf(item)))
                existing.getTimestamp("createdAt") != null -> ops.add(MirrorOp.Update(ref, updateMapOf(item)))
                else -> {
                    ref.delete().await()
                    ops.add(MirrorOp.Create(ref, createMapOf(item)))
                }
            }
        }

        ops.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { op ->
                when (op) {
                    is MirrorOp.Delete -> batch.delete(op.ref)
                    is MirrorOp.Create -> batch.set(op.ref, op.data)
                    is MirrorOp.Update -> batch.update(op.ref, op.data)
                }
            }
            batch.commit().await()
        }
    }

    // --- Clear all user cloud data ---

    override suspend fun clearAllUserData(): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            listOf(profilesCol(uid), subscriptionsCol(uid), rulesCol(uid)).forEach { col ->
                val docs = col.get().await().documents
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            runCatching { settingsDoc(uid).delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
