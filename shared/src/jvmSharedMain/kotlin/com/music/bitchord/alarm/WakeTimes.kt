package com.music.bitchord.alarm

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Wake up to music's clock math, shared by the phone's alarm and the computer app's timer. */
object WakeTimes {
    /**
     * The next moment the clock reads [minuteOfDay] after [nowMillis], in [zone]:
     * later today, or tomorrow when that time has passed. A time skipped by a
     * daylight-saving jump moves forward with the clock.
     */
    fun nextTrigger(nowMillis: Long, minuteOfDay: Int, zone: ZoneId): Long {
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        val time = LocalTime.of((minuteOfDay / 60).coerceIn(0, 23), (minuteOfDay % 60).coerceIn(0, 59))
        var next = now.toLocalDate().atTime(time).atZone(zone)
        if (!next.isAfter(now)) next = now.toLocalDate().plusDays(1).atTime(time).atZone(zone)
        return next.toInstant().toEpochMilli()
    }

    /** "7:05" style label for a minute of the day, 24-hour or 12-hour as the phone is set. */
    fun label(minuteOfDay: Int, is24Hour: Boolean): String {
        val h = minuteOfDay / 60
        val m = minuteOfDay % 60
        return if (is24Hour) {
            "%d:%02d".format(h, m)
        } else {
            val h12 = if (h % 12 == 0) 12 else h % 12
            "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
        }
    }
}
