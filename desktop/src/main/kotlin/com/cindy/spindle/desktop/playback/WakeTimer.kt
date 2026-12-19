package com.cindy.spindle.desktop.playback

import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.alarm.WakeTimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/**
 * Wake up to music on a computer: at the chosen time each day, the song that
 * was playing carries on, or, with nothing loaded, the recently played songs
 * start. It runs while Spindle is open; a computer has no alarm that starts a
 * closed app.
 */
class WakeTimer(
    private val settings: DesktopSettings,
    private val player: PlayerController,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        scope.launch {
            combine(settings.wakeAlarmEnabled, settings.wakeAlarmMinute) { on, minute -> on to minute }
                .collectLatest { (on, minute) ->
                    if (!on) return@collectLatest
                    while (true) {
                        val at = WakeTimes.nextTrigger(clock(), minute, zone())
                        // Short naps instead of one long one, so a computer waking from
                        // sleep or a clock change is noticed within half a minute.
                        while (clock() < at) delay((at - clock()).coerceIn(1, NAP_MS))
                        if (isOnTime(at, clock())) withContext(Dispatchers.Main) { fire() }
                    }
                }
        }
    }

    private fun fire() {
        val state = player.state.value
        when {
            state.song != null -> if (!state.isPlaying) player.togglePlayPause()
            settings.recentlyPlayed.value.isNotEmpty() -> player.playSongs(settings.recentlyPlayed.value, 0)
        }
    }

    companion object {
        private const val NAP_MS = 30_000L
        private const val LATE_MS = 10 * 60_000L

        /**
         * A computer asleep through the alarm wakes up long after it: music then
         * would be a surprise, so an alarm more than ten minutes late is skipped.
         */
        internal fun isOnTime(at: Long, now: Long): Boolean = now - at <= LATE_MS
    }
}
