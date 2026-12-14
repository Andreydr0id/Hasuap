package com.example

import com.example.core.NodeSortMode
import com.example.core.ProxiesGrouping
import com.example.core.SubscriptionFetcher
import com.example.model.Subscription
import com.example.model.VpnProfile
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ProxiesGroupingTest {

    private fun sub(id: String, name: String, enabled: Boolean = true, webPageUrl: String = "") =
        Subscription(
            id = id,
            name = name,
            url = "https://example.com/$id",
            enabled = enabled,
            webPageUrl = webPageUrl
        )

    private fun node(
        id: String,
        name: String,
        subId: String? = null,
        ping: Int = 0,
        favorite: Boolean = false,
        lowPriority: Boolean = false,
        protocol: String = "vless",
        security: String = "reality",
        address: String = "1.2.3.4",
        sni: String = "cdn.example.com",
        createdSec: Long = 0L
    ) = VpnProfile(
        id = id,
        name = name,
        protocol = protocol,
        address = address,
        port = 443,
        security = security,
        sni = sni,
        subscriptionId = subId,
        lastPingMs = ping,
        favorite = favorite,
        lowPriority = lowPriority,
        createdAt = if (createdSec > 0L) Timestamp(createdSec, 0) else null
    )

    @Test
    fun filterActivePoolProfiles_excludesPausedSubscriptionNodesOnly() {
        val subs = listOf(
            sub("s1", "Alpha", enabled = true),
            sub("s2", "Beta", enabled = false)
        )
        val profiles = listOf(
            node("n1", "Alpha 1", subId = "s1"),
            node("n2", "Beta 1", subId = "s2"),
            node("n3", "Manual 1", subId = null),
            node("n4", "Orphan 1", subId = "deleted_sub")
        )

        val active = ProxiesGrouping.filterActivePoolProfiles(profiles, subs)
        assertEquals(listOf("n1", "n3", "n4"), active.map { it.id })
    }

    @Test
    fun groupProfilesForDisplay_groupsFavoritesSubsAndManualAndSortsInsideEachGroup() {
        val subs = listOf(
            sub("s1", "Provider A", enabled = true),
            sub("s2", "Provider B", enabled = false),
            sub("s3", "Empty Provider", enabled = true)
        )
        val profiles = listOf(
            node("a2", "DE Slow", subId = "s1", ping = 120),
            node("a1", "NL Fast", subId = "s1", ping = 40, favorite = true),
            node("a3", "US Low", subId = "s1", ping = 25, lowPriority = true),
            node("b1", "FI Beta", subId = "s2", ping = 80, favorite = true),
            node("m2", "Manual Z", subId = null, ping = 150),
            node("m1", "Manual A", subId = "missing_sub", ping = 30)
        )

        val grouped = ProxiesGrouping.groupProfilesForDisplay(
            profiles = profiles,
            subscriptions = subs,
            activeFilter = "all",
            query = "",
            sortMode = NodeSortMode.PING
        )

        // Favorites pinned at top sorted by ping
        assertEquals(listOf("a1", "b1"), grouped.favorites.map { it.id })

        // Empty subscription s3 omitted; s1 and s2 preserved in subscription list order
        assertEquals(listOf("s1", "s2"), grouped.subscriptionGroups.map { it.subscription.id })
        assertFalse(grouped.subscriptionGroups[0].isPaused)
        assertTrue(grouped.subscriptionGroups[1].isPaused)

        // Inside s1 sorted by PING mode: favorite (a1) -> normal (a2) -> lowPriority (a3)
        assertEquals(listOf("a1", "a2", "a3"), grouped.subscriptionGroups[0].nodes.map { it.id })

        // Manual + orphan grouped together and sorted by ping
        assertEquals(listOf("m1", "m2"), grouped.manualNodes.map { it.id })

        // Name sorting applies inside each group independently
        val byName = ProxiesGrouping.groupProfilesForDisplay(
            profiles = profiles,
            subscriptions = subs,
            activeFilter = "all",
            query = "",
            sortMode = NodeSortMode.NAME
        )
        assertEquals(listOf("a2", "a1", "a3"), byName.subscriptionGroups[0].nodes.map { it.id })
        assertEquals(listOf("m1", "m2"), byName.manualNodes.map { it.id })
    }

    @Test
    fun groupProfilesForDisplay_filtersByProtocolRealityAndSearchQuery() {
        val subs = listOf(sub("s1", "Main Sub"))
        val profiles = listOf(
            node("n1", "Helsinki", subId = "s1", protocol = "vless", security = "reality", sni = "yahoo.com"),
            node("n2", "Tokyo", subId = "s1", protocol = "trojan", security = "tls", sni = "jp.example.net"),
            node("n3", "Manual Hy2", subId = null, protocol = "hysteria2", security = "tls", address = "9.9.9.9")
        )

        val realityOnly = ProxiesGrouping.groupProfilesForDisplay(
            profiles = profiles,
            subscriptions = subs,
            activeFilter = "reality",
            query = "",
            sortMode = NodeSortMode.NAME
        )
        assertEquals(1, realityOnly.subscriptionGroups.size)
        assertEquals(listOf("n1"), realityOnly.subscriptionGroups[0].nodes.map { it.id })
        assertTrue(realityOnly.manualNodes.isEmpty())

        val queryBySni = ProxiesGrouping.groupProfilesForDisplay(
            profiles = profiles,
            subscriptions = subs,
            activeFilter = "all",
            query = "jp.example",
            sortMode = NodeSortMode.RECENT
        )
        assertEquals(listOf("n2"), queryBySni.subscriptionGroups[0].nodes.map { it.id })
        assertTrue(queryBySni.manualNodes.isEmpty())
    }

    @Test
    fun parseWebPageUrl_validatesHttpAndBase64AndRejectsUnsafeSchemes() {
        assertEquals(
            "https://panel.example.com/user",
            SubscriptionFetcher.parseWebPageUrl("  https://panel.example.com/user  ")
        )
        assertEquals(
            "http://portal.local:8080/login",
            SubscriptionFetcher.parseWebPageUrl("http://portal.local:8080/login")
        )

        val encoded = Base64.getEncoder().encodeToString("https://billing.example.org/me".toByteArray())
        assertEquals(
            "https://billing.example.org/me",
            SubscriptionFetcher.parseWebPageUrl("base64:$encoded")
        )

        assertNull(SubscriptionFetcher.parseWebPageUrl("javascript:alert(1)"))
        assertNull(SubscriptionFetcher.parseWebPageUrl("intent://foo#Intent;end"))
        assertNull(SubscriptionFetcher.parseWebPageUrl("file:///etc/passwd"))
        assertNull(SubscriptionFetcher.parseWebPageUrl("   "))
    }

    @Test
    fun subscriptionSerialization_preservesEnabledAndWebPageUrl() {
        val s = sub("s1", "My Provider", enabled = false, webPageUrl = "https://cp.example.com")
        val createMap = s.toCreateMap()
        assertEquals(false, createMap["enabled"])
        assertEquals("https://cp.example.com", createMap["webPageUrl"])

        val updateMap = s.toUpdateMap()
        assertEquals(false, updateMap["enabled"])
        assertEquals("https://cp.example.com", updateMap["webPageUrl"])
        assertFalse(updateMap.containsKey("createdAt"))

        val refreshMap = s.toRefreshMap()
        assertEquals("https://cp.example.com", refreshMap["webPageUrl"])
        assertFalse(refreshMap.containsKey("enabled"))
    }
}
