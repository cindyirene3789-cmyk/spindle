package com.cindy.spindle.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.cindy.spindle.desktop.ui.SettingsPage
import com.cindy.spindle.desktop.ui.SpindleTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_settings_about
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AppLanguageTest {
    private val original = Locale.getDefault()

    @AfterTest
    fun restoreLocale() = Locale.setDefault(original)

    @Test
    fun blankFollowsTheSystem() {
        val system = Locale.forLanguageTag("de-DE")
        assertEquals(system, localeFor("", system))
        assertEquals(system, localeFor("  ", system))
    }

    @Test
    fun aChosenLanguageWinsOverTheSystem() {
        val system = Locale.forLanguageTag("de-DE")
        assertEquals("en", localeFor("en", system).language)
        assertEquals("fil", localeFor("fil", system).language)
    }

    @Test
    fun stringsOutsideCompositionFollowTheDefaultLocale() = runBlocking {
        Locale.setDefault(localeFor("fil", original))
        assertEquals("Tungkol", getString(Res.string.desktop_settings_about))
        Locale.setDefault(localeFor("en", original))
        assertEquals("About", getString(Res.string.desktop_settings_about))
    }

    /** Picking a language in Settings changes the words on screen at once, as Main wires it. */
    @Test
    fun settingsSwitchesTheLanguageLive() {
        val settings = DesktopSettings(File.createTempFile("spindle-language", ".json").apply { delete(); deleteOnExit() })
        settings.setLanguage("en")
        runDesktopComposeUiTest(width = 1280, height = 2400) {
            setContent {
                val language by settings.language.collectAsState()
                WithAppLanguage(language, original) { SpindleTheme { SettingsPage(settings) } }
            }
            waitForIdle()
            onNode(hasText("About")).assertExists()

            onNode(hasText("Filipino") and hasClickAction()).performClick(); waitForIdle()
            assertEquals("fil", settings.language.value)
            onNode(hasText("Tungkol")).assertExists()
            onNode(hasText("Wika ng app")).assertExists()

            onNode(hasText("Ingles") and hasClickAction()).performClick(); waitForIdle()
            assertEquals("en", settings.language.value)
            onNode(hasText("About")).assertExists()
        }
    }
}
