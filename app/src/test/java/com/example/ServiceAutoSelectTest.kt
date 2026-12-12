package com.example

import com.example.core.ServerMatchStatus
import com.example.core.ServerServiceMatchResult
import com.example.core.ServiceFailReason
import com.example.core.ServiceReachabilityChecker
import com.example.core.ServiceServerMatcher
import com.example.model.AutoSelectConfig
import com.example.model.CustomServiceTile
import com.example.model.VpnProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceAutoSelectTest {

    @Test
    fun autoSelectConfig_roundTripsServiceTargetAndResolvesBuiltInAndCustom() {
        val builtIn = AutoSelectConfig(
            preferFavorites = true,
            targetServiceId = "gemini"
        )
        val restoredBuiltIn = AutoSelectConfig.fromMap(builtIn.toMap())
        assertEquals("gemini", restoredBuiltIn.targetServiceId)
        assertTrue(restoredBuiltIn.hasTargetService())
        val resolvedGemini = restoredBuiltIn.resolveTargetService()
        assertNotNull(resolvedGemini)
        assertEquals("gemini", resolvedGemini?.id)

        val custom = AutoSelectConfig(
            targetServiceId = ServiceReachabilityChecker.CUSTOM_TARGET_ID,
            targetServiceUrl = "https://reddit.com"
        )
        val restoredCustom = AutoSelectConfig.fromMap(custom.toMap())
        val resolvedCustom = restoredCustom.resolveTargetService()
        assertNotNull(resolvedCustom)
        assertEquals(ServiceReachabilityChecker.CUSTOM_TARGET_ID, resolvedCustom?.id)
        assertEquals("reddit.com", resolvedCustom?.host)

        val customTile = CustomServiceTile(
            id = "custom_svc_1",
            name = "My Portal",
            url = "https://example.org"
        )
        val fromTile = AutoSelectConfig(targetServiceId = "custom_svc_1")
        val resolvedTile = fromTile.resolveTargetService(listOf(customTile))
        assertNotNull(resolvedTile)
        assertEquals("My Portal", resolvedTile?.name)
        assertEquals("example.org", resolvedTile?.host)

        val empty = AutoSelectConfig()
        assertFalse(empty.hasTargetService())
        assertNull(empty.resolveTargetService())
    }

    @Test
    fun orderServiceAutoCandidates_prioritizesFavoritesRegionsAndLowPing() {
        val low = VpnProfile(id = "low", name = "NL Fast Low", address = "1.1.1.1", port = 443, lastPingMs = 15, lowPriority = true)
        val regularSlow = VpnProfile(id = "reg_slow", name = "US Slow", address = "2.2.2.2", port = 443, lastPingMs = 200)
        val regularRegion = VpnProfile(id = "reg_nl", name = "NL Regular", address = "3.3.3.3", port = 443, lastPingMs = 90)
        val fav = VpnProfile(id = "fav_de", name = "DE Favorite", address = "4.4.4.4", port = 443, lastPingMs = 70, favorite = true)
        val infoNode = VpnProfile(id = "info", name = "Expire Info", address = "5.5.5.5", port = 443, lastPingMs = 5)

        val ordered = ServiceServerMatcher.orderServiceAutoCandidates(
            profiles = listOf(low, regularSlow, regularRegion, fav, infoNode),
            rules = AutoSelectConfig(
                preferFavorites = true,
                preferredRegions = "NL, DE",
                excludeNameKeywords = "info, expire"
            ),
            activeProfileId = "reg_slow"
        )

        assertEquals(listOf("fav_de", "reg_nl", "reg_slow", "low"), ordered.map { it.id })

        val speedFirst = ServiceServerMatcher.orderServiceAutoCandidates(
            profiles = listOf(low, regularSlow, regularRegion, fav, infoNode),
            rules = AutoSelectConfig(
                preferFavorites = false,
                preferredRegions = "NL, DE",
                excludeNameKeywords = "info, expire"
            ),
            activeProfileId = "reg_slow"
        )
        assertEquals(listOf("fav_de", "reg_nl", "reg_slow", "low"), speedFirst.map { it.id })

        val favSlow = fav.copy(lastPingMs = 250)
        val noFavPriority = ServiceServerMatcher.orderServiceAutoCandidates(
            profiles = listOf(regularRegion, favSlow),
            rules = AutoSelectConfig(preferFavorites = false),
            activeProfileId = null
        )
        assertEquals(listOf("reg_nl", "fav_de"), noFavPriority.map { it.id })
    }

    @Test
    fun selectBestWorkingResult_ignoresGeoBlockedAndRespectsPriorities() {
        val netherlandsGeoBlocked = ServerServiceMatchResult(
            profile = VpnProfile(id = "nl", name = "NL Fast", address = "1.1.1.1", port = 443, favorite = true),
            status = ServerMatchStatus.GEO_BLOCKED,
            latencyMs = 30
        )
        val usaAvailableLowPri = ServerServiceMatchResult(
            profile = VpnProfile(id = "us_low", name = "US Low", address = "2.2.2.2", port = 443, lowPriority = true),
            status = ServerMatchStatus.AVAILABLE,
            latencyMs = 55
        )
        val finlandAvailableFav = ServerServiceMatchResult(
            profile = VpnProfile(id = "fi_fav", name = "FI Star", address = "3.3.3.3", port = 443, favorite = true),
            status = ServerMatchStatus.AVAILABLE,
            latencyMs = 120
        )
        val germanyAvailableRegular = ServerServiceMatchResult(
            profile = VpnProfile(id = "de_reg", name = "DE Regular", address = "4.4.4.4", port = 443),
            status = ServerMatchStatus.AVAILABLE,
            latencyMs = 80
        )
        val broken = ServerServiceMatchResult(
            profile = VpnProfile(id = "dead", name = "Dead", address = "5.5.5.5", port = 443),
            status = ServerMatchStatus.BLOCKED,
            failReason = ServiceFailReason.TIMEOUT
        )

        val all = listOf(netherlandsGeoBlocked, usaAvailableLowPri, finlandAvailableFav, germanyAvailableRegular, broken)

        val favWinner = ServiceServerMatcher.selectBestWorkingResult(
            results = all,
            rules = AutoSelectConfig(preferFavorites = true)
        )
        assertEquals("fi_fav", favWinner?.profile?.id)

        val speedWinner = ServiceServerMatcher.selectBestWorkingResult(
            results = all,
            rules = AutoSelectConfig(preferFavorites = false)
        )
        assertEquals("de_reg", speedWinner?.profile?.id)

        val geoOnlyWinner = ServiceServerMatcher.selectBestWorkingResult(
            results = listOf(netherlandsGeoBlocked, broken),
            rules = AutoSelectConfig()
        )
        assertNull(geoOnlyWinner)
    }
}
