package com.example

import com.example.data.HwidConfig
import com.example.data.LocalAppPrefs
import com.example.i18n.AppLanguage
import com.example.i18n.EnglishStrings
import com.example.i18n.RussianStrings
import com.example.i18n.stringsFor
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupWizardUnitTest {

    @Test
    fun localAppPrefs_defaultsToSetupIncompleteWithRussianAndSystemTheme() {
        val prefs = LocalAppPrefs()
        assertFalse(prefs.setupCompleted)
        assertEquals(AppLanguage.RU, prefs.language)
        assertEquals(ThemeMode.SYSTEM, prefs.themeMode)
        assertTrue(prefs.dynamicColor)
        assertFalse(prefs.hwid.enabled)
    }

    @Test
    fun hwidConfig_headersIncludeHwidAndOptionalFieldsOnlyWhenEnabled() {
        val disabled = HwidConfig(enabled = false, hwid = "abc12345", sendDeviceInfo = true, sendLocale = true)
        val disabledHeaders = disabled.buildHeadersMap()
        assertFalse(disabledHeaders.containsKey("x-hwid"))
        assertFalse(disabledHeaders.containsKey("x-device-locale"))

        val enabled = disabled.copy(enabled = true)
        val enabledHeaders = enabled.buildHeadersMap()
        assertEquals("abc12345", enabledHeaders["x-hwid"])
        assertEquals("Android", enabledHeaders["x-device-os"])
        assertTrue(enabledHeaders.containsKey("x-device-locale"))
    }

    @Test
    fun localization_wizardStringsNonEmptyInBothLanguages() {
        assertEquals(RussianStrings, stringsFor(AppLanguage.RU))
        assertEquals(EnglishStrings, stringsFor(AppLanguage.EN))

        listOf(RussianStrings, EnglishStrings).forEach { s ->
            assertTrue(s.wizardLangTitle.isNotBlank())
            assertTrue(s.wizardThemeTitle.isNotBlank())
            assertTrue(s.wizardHwidTitle.isNotBlank())
            assertTrue(s.wizardAccountTitle.isNotBlank())
            assertTrue(s.settingsWizardTitle.isNotBlank())
            assertTrue(s.wizardStepCounter.contains("%d"))
        }
    }
}
