package com.music.bitchord.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.music.bitchord.MainActivity
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.widget.MediaWidgetActions
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Wake up to music: at the chosen time each day, the last queue plays, the
 * same queue the widget's play button would start. Downloaded songs play with
 * no connection; a streamed one needs the phone online at that moment.
 *
 * Set as an alarm clock (the clock icon in the status bar shows it), which is
 * what lets playback start while the phone is asleep and the app is closed.
 */
object WakeAlarm {
    /** Puts the alarm where the settings say: scheduled for the next time, or cancelled. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        val fire = firePendingIntent(app)
        manager.cancel(fire)
        if (!AppSettings.wakeAlarmEnabled.value) return
        val at = nextTrigger(System.currentTimeMillis(), AppSettings.wakeAlarmMinute.value, ZoneId.systemDefault())
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canExact) {
            val show = PendingIntent.getActivity(
                app,
                REQUEST_SHOW,
                Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fire)
        } else {
            // Without the exact-alarm permission Android may run it a few minutes late.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        }
    }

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

    private fun firePendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_FIRE,
        Intent(context, WakeAlarmReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal const val ACTION_FIRE = "com.music.bitchord.alarm.FIRE"
    private const val REQUEST_FIRE = 300
    private const val REQUEST_SHOW = 301
}

/** Fires the alarm and books tomorrow's; also puts it back after a restart or time change. */
class WakeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WakeAlarm.ACTION_FIRE -> {
                context.sendBroadcast(
                    Intent(context, MediaWidgetActions::class.java).setAction(MediaWidgetActions.ACTION_PLAY),
                )
                WakeAlarm.sync(context)
            }
            Intent.ACTION_BOOT_COMPLETED,
            // An update wipes the app's alarms; book it again straight away.
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> WakeAlarm.sync(context)
        }
    }
}
