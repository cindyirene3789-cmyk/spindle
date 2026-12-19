package com.cindy.spindle.desktop.playback

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WakeTimerTest {
    @Test
    fun firesOnTimeOrALittleLate() {
        assertTrue(WakeTimer.isOnTime(at = 1_000_000, now = 1_000_000))
        assertTrue(WakeTimer.isOnTime(at = 1_000_000, now = 1_000_000 + 9 * 60_000))
    }

    @Test
    fun skipsAnAlarmSleptThrough() {
        assertFalse(WakeTimer.isOnTime(at = 1_000_000, now = 1_000_000 + 11 * 60_000))
        assertFalse(WakeTimer.isOnTime(at = 1_000_000, now = 1_000_000 + 3 * 60 * 60_000))
    }
}
