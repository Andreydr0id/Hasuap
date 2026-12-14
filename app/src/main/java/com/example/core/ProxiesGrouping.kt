package com.example.core

import com.example.model.Subscription
import com.example.model.VpnProfile

enum class NodeSortMode {
    PING,
    NAME,
    RECENT
}

data class SubscriptionNodeGroup(
    val subscription: Subscription,
    val nodes: List<VpnProfile>,
    val isPaused: Boolean
)

data class GroupedServerNodes(
    val favorites: List<VpnProfile>,
    val subscriptionGroups: List<SubscriptionNodeGroup>,
    val manualNodes: List<VpnProfile>
) {
    val totalNodesCount: Int
        get() = subscriptionGroups.sumOf { it.nodes.size } + manualNodes.size

    val isEmpty: Boolean
        get() = favorites.isEmpty() && subscriptionGroups.isEmpty() && manualNodes.isEmpty()
}

object ProxiesGrouping {

    const val GROUP_FAVORITES_ID = "__group_favorites__"
    const val GROUP_MANUAL_ID = "__group_manual__"

    fun filterActivePoolProfiles(
        profiles: List<VpnProfile>,
        subscriptions: List<Subscription>
    ): List<VpnProfile> {
        if (profiles.isEmpty() || subscriptions.isEmpty()) return profiles
        val pausedIds = subscriptions.asSequence()
            .filter { !it.enabled && it.id.isNotBlank() }
            .map { it.id }
            .toHashSet()
        if (pausedIds.isEmpty()) return profiles
        return profiles.filter { profile ->
            val subId = profile.subscriptionId
            subId.isNullOrBlank() || subId !in pausedIds
        }
    }

    fun sortNodes(
        nodes: List<VpnProfile>,
        sortMode: NodeSortMode
    ): List<VpnProfile> {
        if (nodes.size <= 1) return nodes
        return nodes.sortedWith(
            when (sortMode) {
                NodeSortMode.PING -> compareBy<VpnProfile>(
                    {
                        when {
                            it.favorite -> 0
                            it.lowPriority -> 2
                            else -> 1
                        }
                    },
                    {
                        when {
                            it.lastPingMs in 1..60000 -> it.lastPingMs
                            it.lastPingMs == -1 -> 90000
                            else -> 99999
                        }
                    }
                ).thenBy { it.name.lowercase() }
                NodeSortMode.NAME -> compareBy { it.name.lowercase() }
                NodeSortMode.RECENT -> compareByDescending<VpnProfile> { it.createdAt?.seconds ?: 0L }
                    .thenBy { it.name.lowercase() }
            }
        )
    }

    fun matchesFilterAndQuery(
        profile: VpnProfile,
        activeFilter: String,
        query: String
    ): Boolean {
        val matchesFilter = when (activeFilter) {
            "all" -> true
            "fav" -> profile.favorite
            "reality" -> profile.security.equals("reality", ignoreCase = true)
            else -> profile.protocol.equals(activeFilter, ignoreCase = true)
        }
        if (!matchesFilter) return false
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return profile.name.lowercase().contains(q) ||
            profile.address.lowercase().contains(q) ||
            profile.sni.lowercase().contains(q) ||
            profile.protocol.lowercase().contains(q)
    }

    fun groupProfilesForDisplay(
        profiles: List<VpnProfile>,
        subscriptions: List<Subscription>,
        activeFilter: String,
        query: String,
        sortMode: NodeSortMode
    ): GroupedServerNodes {
        val filtered = profiles.filter { matchesFilterAndQuery(it, activeFilter, query) }
        val knownSubIds = subscriptions.asSequence()
            .mapNotNull { it.id.takeIf(String::isNotBlank) }
            .toHashSet()

        val favorites = if (activeFilter == "fav") {
            // When user explicitly filters to Favorites, avoid repeating an extra Favorites section
            // if only favorites exist; still group them in Favorites at top for consistent view.
            sortNodes(filtered.filter { it.favorite }, sortMode)
        } else {
            sortNodes(filtered.filter { it.favorite }, sortMode)
        }

        val bySubId = filtered
            .filter { !it.subscriptionId.isNullOrBlank() && it.subscriptionId in knownSubIds }
            .groupBy { it.subscriptionId!! }

        val subGroups = subscriptions.mapNotNull { sub ->
            val nodes = bySubId[sub.id].orEmpty()
            if (nodes.isEmpty()) {
                null
            } else {
                SubscriptionNodeGroup(
                    subscription = sub,
                    nodes = sortNodes(nodes, sortMode),
                    isPaused = !sub.enabled
                )
            }
        }

        val manualNodes = sortNodes(
            filtered.filter { it.subscriptionId.isNullOrBlank() || it.subscriptionId !in knownSubIds },
            sortMode
        )

        return GroupedServerNodes(
            favorites = favorites,
            subscriptionGroups = subGroups,
            manualNodes = manualNodes
        )
    }
}
