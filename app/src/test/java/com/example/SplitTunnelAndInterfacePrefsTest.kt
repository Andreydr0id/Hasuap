package com.example

import com.example.core.SplitTunnelSearchHelper
import com.example.data.LocalAppPrefs
import com.example.model.InstalledAppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitTunnelAndInterfacePrefsTest {

    private val sampleApps = listOf(
        InstalledAppInfo(
            packageName = "org.telegram.messenger",
            label = "Telegram",
            isSystem = false,
            uid = 10243
        ),
        InstalledAppInfo(
            packageName = "com.android.chrome",
            label = "Chrome",
            isSystem = true,
            uid = 10118
        ),
        InstalledAppInfo(
            packageName = "ru.sberbankmobile",
            label = "СберБанк Онлайн",
            isSystem = false,
            uid = 10315
        )
    )

    @Test
    fun unifiedSearch_matchesAppNamePackageNameAndUidId() {
        val byName = SplitTunnelSearchHelper.filterApps(
            apps = sampleApps,
            selectedSet = emptySet(),
            query = "сбер",
            showSystemApps = false
        )
        assertEquals(listOf("ru.sberbankmobile"), byName.map { it.packageName })

        val byPackage = SplitTunnelSearchHelper.filterApps(
            apps = sampleApps,
            selectedSet = emptySet(),
            query = "org.telegram",
            showSystemApps = false
        )
        assertEquals(listOf("org.telegram.messenger"), byPackage.map { it.packageName })

        val byNumericId = SplitTunnelSearchHelper.filterApps(
            apps = sampleApps,
            selectedSet = emptySet(),
            query = "10243",
            showSystemApps = false
        )
        assertEquals(listOf("org.telegram.messenger"), byNumericId.map { it.packageName })

        val byIdPrefix = SplitTunnelSearchHelper.filterApps(
            apps = sampleApps,
            selectedSet = emptySet(),
            query = "id:10315",
            showSystemApps = false
        )
        assertEquals(listOf("ru.sberbankmobile"), byIdPrefix.map { it.packageName })

        val byUidPrefixSystemExact = SplitTunnelSearchHelper.filterApps(
            apps = sampleApps,
            selectedSet = emptySet(),
            query = "uid:10118",
            showSystemApps = false
        )
        assertEquals(listOf("com.android.chrome"), byUidPrefixSystemExact.map { it.packageName })
    }

    @Test
    fun unifiedSearch_directAddCandidateDetectsUnknownPackageIdsOnly() {
        val known = sampleApps.map { it.packageName }.toSet()

        assertEquals(
            "com.example.customvpn",
            SplitTunnelSearchHelper.directAddCandidate("  com.example.customvpn  ", known)
        )
        // Already known package (case-insensitive) should not show duplicate add card
        assertNull(SplitTunnelSearchHelper.directAddCandidate("ORG.TELEGRAM.MESSENGER", known))
        // Plain words or numeric IDs are search terms, not package IDs
        assertNull(SplitTunnelSearchHelper.directAddCandidate("telegram", known))
        assertNull(SplitTunnelSearchHelper.directAddCandidate("10243", known))
        assertNull(SplitTunnelSearchHelper.directAddCandidate("com.", known))
    }

    @Test
    fun unifiedSearch_keepsSelectedAppsFirstAndRespectsSystemFilter() {
        val noSystem = SplitTunnelSearchHelper.filterApps(
            apps = sampleApps,
            selectedSet = setOf("com.android.chrome"),
            query = "",
            showSystemApps = false
        )
        // Selected system app stays visible and sorted first
        assertEquals("com.android.chrome", noSystem.first().packageName)
        assertTrue(noSystem.any { it.packageName == "org.telegram.messenger" })
        assertTrue(noSystem.any { it.packageName == "ru.sberbankmobile" })
    }

    @Test
    fun localAppPrefs_sanitizesSideMarginAndUiScaleBounds() {
        val defaults = LocalAppPrefs()
        assertEquals(16, defaults.sanitizedSideMarginDp)
        assertEquals(100, defaults.sanitizedUiScalePercent)

        val tooSmall = LocalAppPrefs(sideMarginDp = -10, uiScalePercent = 40)
        assertEquals(LocalAppPrefs.MIN_SIDE_MARGIN_DP, tooSmall.sanitizedSideMarginDp)
        assertEquals(LocalAppPrefs.MIN_UI_SCALE_PERCENT, tooSmall.sanitizedUiScalePercent)

        val tooLarge = LocalAppPrefs(sideMarginDp = 99, uiScalePercent = 250)
        assertEquals(LocalAppPrefs.MAX_SIDE_MARGIN_DP, tooLarge.sanitizedSideMarginDp)
        assertEquals(LocalAppPrefs.MAX_UI_SCALE_PERCENT, tooLarge.sanitizedUiScalePercent)
    }
}
