package com.cindy.spindle.desktop.settings

import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.playback.EqualizerPreset
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EqualizerSettingsTest {
    private fun tempFile() = File.createTempFile("spindle-eq", ".json").apply { delete(); deleteOnExit() }

    @Test
    fun defaultsMatchThePhone() {
        val eq = DesktopSettings(tempFile()).equalizer.value
        assertFalse(eq.enabled)
        assertEquals(EqualizerMode.DYNAMIC, eq.modeValue)
        assertEquals(EqualizerPreset.FLAT, eq.preset)
        assertTrue(eq.autoPreamp)
        assertTrue(eq.limiter)
    }

    @Test
    fun recommendedIsEditableAndResetGoesBackToFlat() {
        val s = DesktopSettings(tempFile())
        s.setEqualizerPreset(EqualizerPreset.RECOMMENDED)
        assertEquals(EqualizerPreset.RECOMMENDED, s.equalizer.value.preset)
        s.setEqualizerBands(s.equalizer.value.bands.toMutableList().also { it[0] = 6f })
        assertEquals(EqualizerPreset.CUSTOM, s.equalizer.value.preset)
        s.setEqualizerPreset(EqualizerPreset.FLAT)
        assertEquals(EqualizerPreset.FLAT, s.equalizer.value.preset)
    }

    @Test
    fun everythingIsKeptBetweenLaunches() {
        val file = tempFile()
        DesktopSettings(file).apply {
            setEqualizerEnabled(true)
            setEqualizerMode(EqualizerMode.MANUAL)
            setEqualizerPreset(EqualizerPreset.RECOMMENDED)
            saveCustomEqualizerPreset("Mine")
            setEqualizerTone(3, -2)
            setEqualizerFocused(true)
            setEqualizerLimiter(false)
            setEqualizerBalance(0.25f) // debounced; the immediate save after it writes it too
            setEqualizerAutoPreamp(false)
        }
        val eq = DesktopSettings(file).equalizer.value
        assertTrue(eq.enabled)
        assertEquals(EqualizerMode.MANUAL, eq.modeValue)
        assertEquals(EqualizerPreset.RECOMMENDED.bands, eq.bands)
        assertEquals(listOf("Mine"), eq.customPresets.map { it.name })
        assertEquals(3, eq.toneX)
        assertEquals(-2, eq.toneY)
        assertTrue(eq.focused)
        assertFalse(eq.limiter)
        assertFalse(eq.autoPreamp)
        assertEquals(0.25f, eq.balance)
    }

    @Test
    fun aSliderDragIsSavedShortlyAfter() {
        val file = tempFile()
        DesktopSettings(file).setEqualizerBands(List(12) { 3f })
        Thread.sleep(1_000)
        assertEquals(List(12) { 3f }, DesktopSettings(file).equalizer.value.bands)
    }

    @Test
    fun customPresetsSaveRenameReplaceAndDelete() {
        val s = DesktopSettings(tempFile())
        s.setEqualizerPreset(EqualizerPreset.ROCK)
        val first = s.saveCustomEqualizerPreset("  Car  ")!!
        assertEquals("Car", first.name)
        assertEquals(first, s.equalizer.value.matchingCustomPreset)
        s.setEqualizerPreset(EqualizerPreset.JAZZ)
        val replaced = s.saveCustomEqualizerPreset("car")!!
        assertEquals(first.id, replaced.id)
        assertEquals(1, s.equalizer.value.customPresets.size)
        assertEquals(EqualizerPreset.JAZZ.bands, s.equalizer.value.customPresets.single().bandsDb)
        s.renameCustomEqualizerPreset(first.id, "Drive")
        assertEquals("Drive", s.equalizer.value.customPresets.single().name)
        s.setEqualizerPreset(EqualizerPreset.FLAT)
        s.applyCustomEqualizerPreset(first.id)
        assertEquals(EqualizerPreset.JAZZ.bands, s.equalizer.value.bands)
        s.deleteCustomEqualizerPreset(first.id)
        assertTrue(s.equalizer.value.customPresets.isEmpty())
        assertNull(s.saveCustomEqualizerPreset("   "))
    }

    @Test
    fun handEditedValuesArePulledBackIntoRange() {
        val eq = EqualizerSettings(
            mode = "NOPE", toneX = 99, toneY = -99, balance = 5f,
            bands = List(12) { 40f }, preampDb = Float.NaN,
        ).normalized()
        assertEquals(EqualizerMode.DYNAMIC, eq.modeValue)
        assertEquals(5, eq.toneX)
        assertEquals(-5, eq.toneY)
        assertEquals(1f, eq.balance)
        assertTrue(eq.bands.all { it == 12f })
        assertEquals(0f, eq.preampDb)
    }
}
