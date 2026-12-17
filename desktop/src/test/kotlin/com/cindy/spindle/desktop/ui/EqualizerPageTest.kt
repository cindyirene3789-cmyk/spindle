package com.cindy.spindle.desktop.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.playback.EqualizerPreset
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Uses the Equalizer page as a listener would and checks each control reaches the saved settings. */
@OptIn(ExperimentalTestApi::class)
class EqualizerPageTest {

    private val outDir = System.getProperty("spindle.uiTour").orEmpty()

    @Test
    fun everyControlWorks() {
        val settings = DesktopSettings(File.createTempFile("spindle-eqpage", ".json").apply { delete(); deleteOnExit() })
        // Tall enough that the whole page is on screen, so clicks land where they aim.
        runDesktopComposeUiTest(width = 1280, height = 1700) {
            setContent { SpindleTheme { EqualizerPage(settings) } }
            fun shot(name: String) {
                if (outDir.isBlank()) return
                waitForIdle()
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(File(outDir).apply { mkdirs() }, "$name.png"))
            }
            fun tapText(text: String) = onNode(hasText(text) and hasClickAction()).performClick().also { waitForIdle() }
            val eq = { settings.equalizer.value }

            shot("eq-1-off")
            assertFalse(eq().enabled)
            onNode(hasText("Equalizer", substring = false) and hasClickAction()).performClick(); waitForIdle()
            assertTrue(eq().enabled)
            assertEquals(EqualizerMode.DYNAMIC, eq().modeValue)

            // Tone pad: a click toward the top right means brighter and more forward.
            onNodeWithTag("tone-pad").performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.9f, height * 0.1f)) }
            mainClock.advanceTimeBy(500); waitForIdle()
            assertTrue(eq().toneX > 0 && eq().toneY > 0, "tone ${eq().toneX}, ${eq().toneY}")
            tapText("Focused")
            assertTrue(eq().focused)
            shot("eq-2-dynamic")

            tapText("Manual")
            assertEquals(EqualizerMode.MANUAL, eq().modeValue)
            tapText("Use recommended")
            assertEquals(EqualizerPreset.RECOMMENDED, eq().preset)
            shot("eq-3-recommended")

            // Editing Recommended makes it the listener's own.
            onNodeWithTag("band-0").performSemanticsAction(SemanticsActions.SetProgress) { it(6f) }; waitForIdle()
            assertEquals(6f, eq().bands[0])
            assertEquals(EqualizerPreset.CUSTOM, eq().preset)

            tapText("Save as preset")
            onNodeWithTag("preset-name").performTextInput("Desk speakers"); waitForIdle()
            tapText("Save")
            assertEquals(listOf("Desk speakers"), eq().customPresets.map { it.name })
            shot("eq-4-saved")

            tapText("Bass boost")
            assertEquals(EqualizerPreset.BASS_BOOST, eq().preset)
            tapText("Reset all bands")
            assertEquals(EqualizerPreset.FLAT, eq().preset)
            tapText("Desk speakers")
            assertEquals(6f, eq().bands[0])

            tapText("Limiter")
            assertFalse(eq().limiter)
            tapText("Auto preamp")
            assertFalse(eq().autoPreamp)
            onNodeWithTag("Preamp").performSemanticsAction(SemanticsActions.SetProgress) { it(-3f) }; waitForIdle()
            assertEquals(-3f, eq().preampDb)
            onNodeWithTag("balance").performSemanticsAction(SemanticsActions.SetProgress) { it(-0.5f) }; waitForIdle()
            assertEquals(-0.5f, eq().balance, 0.01f)
            shot("eq-5-edited")

            // Off: the curve stays saved, and the player is told it's off.
            onNode(hasText("Equalizer", substring = false) and hasClickAction()).performClick(); waitForIdle()
            assertFalse(eq().enabled)
            assertFalse(eq().tuning().enabled)
            assertEquals(6f, eq().bands[0])
        }
    }
}
