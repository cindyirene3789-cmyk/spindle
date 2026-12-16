package com.music.bitchord.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class WakeAlarmTest {
    private val manila = ZoneId.of("Asia/Manila")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, zone: ZoneId = manila) =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun laterTodayWhenTheTimeHasNotCome() {
        assertEquals(at(2026, 12, 16, 7, 0), WakeAlarm.nextTrigger(at(2026, 12, 16, 6, 30), 7 * 60, manila))
    }

    @Test
    fun tomorrowWhenTheTimeHasPassedOrIsNow() {
        assertEquals(at(2026, 12, 17, 7, 0), WakeAlarm.nextTrigger(at(2026, 12, 16, 7, 0), 7 * 60, manila))
        assertEquals(at(2026, 12, 17, 7, 0), WakeAlarm.nextTrigger(at(2026, 12, 16, 22, 15), 7 * 60, manila))
    }

    @Test
    fun crossesMonthAndYearEnds() {
        assertEquals(at(2027, 1, 1, 6, 5), WakeAlarm.nextTrigger(at(2026, 12, 31, 23, 59), 6 * 60 + 5, manila))
    }

    @Test
    fun aTimeSkippedByDaylightSavingMovesForward() {
        val ny = ZoneId.of("America/New_York")
        // 2:30 does not exist on 8 March 2026 in New York; the clock reads 3:30 then.
        assertEquals(at(2026, 3, 8, 3, 30, ny), WakeAlarm.nextTrigger(at(2026, 3, 8, 1, 0, ny), 2 * 60 + 30, ny))
    }

    @Test
    fun labelsFollowThePhonesClock() {
        assertEquals("7:05", WakeAlarm.label(7 * 60 + 5, is24Hour = true))
        assertEquals("19:30", WakeAlarm.label(19 * 60 + 30, is24Hour = true))
        assertEquals("7:30 PM", WakeAlarm.label(19 * 60 + 30, is24Hour = false))
        assertEquals("12:00 AM", WakeAlarm.label(0, is24Hour = false))
        assertEquals("12:15 PM", WakeAlarm.label(12 * 60 + 15, is24Hour = false))
    }
}
