package com.example

import com.example.i18n.AppLanguage
import com.example.i18n.EnglishStrings
import com.example.i18n.RussianStrings
import com.example.ui.SettingsGuideCatalog
import com.example.ui.SettingsSearchAction
import com.example.ui.SettingsSearchCatalog
import com.example.ui.SettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchUnitTest {

    @Test
    fun catalog_includesBypassSectionsAndRespectsDynamicColorFlag() {
        val withDynamic = SettingsSearchCatalog.buildEntries(RussianStrings, includeDynamicColor = true)
        val withoutDynamic = SettingsSearchCatalog.buildEntries(RussianStrings, includeDynamicColor = false)

        assertTrue(withDynamic.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.INTERFACE) })
        assertTrue(withDynamic.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.PRESETS) })
        assertTrue(withDynamic.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.TLS_TRICKS) })
        assertTrue(withDynamic.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.WARP) })
        assertTrue(withDynamic.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.USER_GUIDE) })
        assertTrue(withDynamic.any { it.action == SettingsSearchAction.ToggleDynamicColor })
        assertFalse(withoutDynamic.any { it.action == SettingsSearchAction.ToggleDynamicColor })
        assertEquals(withDynamic.size - 1, withoutDynamic.size)
    }

    @Test
    fun filter_matchesDeepSettingsInRussianAndEnglish() {
        val ruEntries = SettingsSearchCatalog.buildEntries(RussianStrings, includeDynamicColor = true)
        val enEntries = SettingsSearchCatalog.buildEntries(EnglishStrings, includeDynamicColor = true)

        val fragmentHits = SettingsSearchCatalog.filter(enEntries, "fragment")
        assertEquals(
            SettingsSearchAction.OpenSection(SettingsSection.TLS_TRICKS),
            fragmentHits.firstOrNull()?.action
        )

        val warpRuHits = SettingsSearchCatalog.filter(ruEntries, "варп")
        assertTrue(warpRuHits.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.WARP) })

        val warpNoiseHits = SettingsSearchCatalog.filter(enEntries, "noise")
        assertTrue(warpNoiseHits.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.WARP) })

        val presetHits = SettingsSearchCatalog.filter(ruEntries, "пресет")
        assertEquals(
            SettingsSearchAction.OpenSection(SettingsSection.PRESETS),
            presetHits.firstOrNull()?.action
        )

        val fakeIpHits = SettingsSearchCatalog.filter(enEntries, "fakeip")
        assertTrue(fakeIpHits.any { it.action == SettingsSearchAction.OpenSection(SettingsSection.CORE_NETWORK) })

        val themeHits = SettingsSearchCatalog.filter(ruEntries, "тема")
        assertTrue(themeHits.any { it.action == SettingsSearchAction.OpenThemeDialog })

        val guideHits = SettingsSearchCatalog.filter(ruEntries, "инструкция")
        assertEquals(
            SettingsSearchAction.OpenSection(SettingsSection.USER_GUIDE),
            guideHits.firstOrNull()?.action
        )

        val marginHitsRu = SettingsSearchCatalog.filter(ruEntries, "отступы")
        assertEquals(
            SettingsSearchAction.OpenSection(SettingsSection.INTERFACE),
            marginHitsRu.firstOrNull()?.action
        )

        val scaleHitsEn = SettingsSearchCatalog.filter(enEntries, "scale")
        assertEquals(
            SettingsSearchAction.OpenSection(SettingsSection.INTERFACE),
            scaleHitsEn.firstOrNull()?.action
        )

        assertFalse(ruEntries.any { it.id == "setup_wizard" })

        val emptyHits = SettingsSearchCatalog.filter(ruEntries, "nonexistent_xyz_999")
        assertTrue(emptyHits.isEmpty())

        assertEquals(ruEntries, SettingsSearchCatalog.filter(ruEntries, "   "))
    }

    @Test
    fun userGuideCatalog_filtersChaptersAndFaqInBothLanguages() {
        val ruChapters = SettingsGuideCatalog.chaptersFor(AppLanguage.RU)
        val enChapters = SettingsGuideCatalog.chaptersFor(AppLanguage.EN)

        assertTrue(ruChapters.size >= 10)
        assertTrue(enChapters.size >= 10)

        val faqOnlyRu = SettingsGuideCatalog.filter(ruChapters, query = "", faqOnly = true)
        assertEquals(1, faqOnlyRu.size)
        assertTrue(faqOnlyRu.first().isFaq)

        val mtuHits = SettingsGuideCatalog.filter(ruChapters, query = "1280", faqOnly = false)
        assertTrue(mtuHits.any { it.targetSection == SettingsSection.CORE_NETWORK })
        assertTrue(mtuHits.any { it.isFaq })

        val emptyGuide = SettingsGuideCatalog.filter(enChapters, query = "unmatched_token_123", faqOnly = false)
        assertTrue(emptyGuide.isEmpty())
    }

    @Test
    fun localization_settingsRedesignStringsNonEmptyInBothLanguages() {
        listOf(RussianStrings, EnglishStrings).forEach { s ->
            assertTrue(s.settingsSearchPlaceholder.isNotBlank())
            assertTrue(s.settingsSearchEmpty.isNotBlank())
            assertTrue(s.settingsGroupBypass.isNotBlank())
            assertTrue(s.settingsTlsSummaryBasic.isNotBlank())
            assertTrue(s.settingsWarpOnSummary.isNotBlank())
            assertTrue(s.settingsWarpOffSummary.isNotBlank())
            assertTrue(s.settingsGuideTitle.isNotBlank())
            assertTrue(s.settingsGuideDesc.isNotBlank())
            assertTrue(s.settingsGuideIntro.isNotBlank())
            assertTrue(s.settingsGuideOpenSectionBtn.isNotBlank())
            assertTrue(s.interfaceTitle.isNotBlank())
            assertTrue(s.interfaceSideMarginTitle.isNotBlank())
            assertTrue(s.interfaceScaleTitle.isNotBlank())
            assertTrue(s.splitAddPackageInline.isNotBlank())
        }
    }
}
