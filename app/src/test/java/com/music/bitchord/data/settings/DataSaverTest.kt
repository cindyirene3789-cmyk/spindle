package com.music.bitchord.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataSaverTest {
    @Test
    fun isOnOnlyWhenMobileDataIsLowAndDownloadsWaitForWifi() {
        assertTrue(DataSaver.isOn(AudioQuality.LOW, wifiOnlyDownloads = true))
        assertFalse(DataSaver.isOn(AudioQuality.LOW, wifiOnlyDownloads = false))
        assertFalse(DataSaver.isOn(AudioQuality.LOSSLESS, wifiOnlyDownloads = true))
    }

    @Test
    fun switchingOffGivesBackTheQualityFromBefore() {
        assertEquals(AudioQuality.LOSSLESS, DataSaver.restoredCellular("LOSSLESS"))
        assertEquals(AudioQuality.HIGH, DataSaver.restoredCellular("HIGH"))
    }

    @Test
    fun switchingOffNeverLeavesItLookingStuckOnLow() {
        assertEquals(AudioQuality.MEDIUM, DataSaver.restoredCellular("LOW"))
        assertEquals(AudioQuality.MEDIUM, DataSaver.restoredCellular(null))
        assertEquals(AudioQuality.MEDIUM, DataSaver.restoredCellular("SOMETHING_OLD"))
    }
}
