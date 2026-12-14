package com.example.data

import com.example.model.ProxySpeedResult
import com.example.model.RoutingRule
import com.example.model.Subscription
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import kotlinx.coroutines.flow.Flow

/**
 * Common data contract implemented by [LocalVaultRepository] (offline / no-account mode)
 * and [FirestoreRepository] (optional Google-authenticated cloud sync mode).
 */
interface HasuapDataRepository {
    suspend fun ensureUserDocument(): Result<Unit>

    fun observeProfiles(): Flow<List<VpnProfile>>
    fun observeSubscriptions(): Flow<List<Subscription>>
    fun observeRoutingRules(): Flow<List<RoutingRule>>
    fun observeTunnelSettings(): Flow<TunnelSettings>

    suspend fun addProfile(profile: VpnProfile): Result<String>
    suspend fun addProfilesBatch(profiles: List<VpnProfile>): Result<Int>
    suspend fun updateProfile(profile: VpnProfile): Result<Unit>
    suspend fun updateProfilePing(profileId: String, pingMs: Int): Result<Unit>
    suspend fun updateProfilePingsBatch(pings: Map<String, Int>): Result<Unit>
    suspend fun updateProfileSpeed(profileId: String, pingMs: Int, speedKbps: Int): Result<Unit>
    suspend fun updateProfileSpeedsBatch(results: Map<String, ProxySpeedResult>): Result<Unit>
    suspend fun toggleFavorite(profileId: String, favorite: Boolean): Result<Unit>
    suspend fun setLowPriority(profileId: String, lowPriority: Boolean): Result<Unit>
    suspend fun deleteProfile(profileId: String): Result<Unit>
    suspend fun replaceProfilesForSubscription(
        subscriptionId: String,
        newProfiles: List<VpnProfile>
    ): Result<Int>
    suspend fun deleteAllProfiles(): Result<Unit>

    suspend fun addSubscription(sub: Subscription): Result<String>
    suspend fun updateSubscription(sub: Subscription): Result<Unit>
    suspend fun setSubscriptionEnabled(subscriptionId: String, enabled: Boolean): Result<Unit>
    suspend fun updateSubscriptionTelemetry(sub: Subscription): Result<Unit>
    suspend fun deleteSubscriptionAndNodes(subscriptionId: String): Result<Unit>

    suspend fun addRoutingRule(rule: RoutingRule): Result<String>
    suspend fun toggleRoutingRule(ruleId: String, enabled: Boolean): Result<Unit>
    suspend fun deleteRoutingRule(ruleId: String): Result<Unit>

    suspend fun saveTunnelSettings(settings: TunnelSettings): Result<Unit>

    suspend fun clearAllUserData(): Result<Unit>
}
