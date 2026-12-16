package com.music.bitchord.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSpeedsTest {
    @Test
    fun theSliderHasAStopOnEveryQuarter() {
        // 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2: seven values, five stops between the ends.
        assertEquals(5, PlaybackSpeeds.STEPS)
    }

    @Test
    fun aDraggedValueLandsOnTheNearestQuarterInsideTheRange() {
        assertEquals(1f, PlaybackSpeeds.snap(1.1f), 0f)
        assertEquals(1.25f, PlaybackSpeeds.snap(1.2f), 0f)
        assertEquals(0.5f, PlaybackSpeeds.snap(0.1f), 0f)
        assertEquals(2f, PlaybackSpeeds.snap(3f), 0f)
    }

    @Test
    fun labelsDropTrailingZeros() {
        assertEquals("1\u00d7", PlaybackSpeeds.label(1f))
        assertEquals("1.25\u00d7", PlaybackSpeeds.label(1.25f))
        assertEquals("0.5\u00d7", PlaybackSpeeds.label(0.5f))
        assertEquals("2\u00d7", PlaybackSpeeds.label(2f))
    }
}
