package com.cindy.spindle.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SleepTimerTest {

    private fun waitFor(ms: Long, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!condition() && System.currentTimeMillis() < end) Thread.sleep(10)
    }

    @Test
    fun timerTurnsItselfOffWhenItFires() {
        val player = PlayerController()
        player.setSleepTimer(80)
        assertNotNull(player.state.value.sleepAtMs)
        waitFor(2_000) { player.state.value.sleepAtMs == null }
        assertNull(player.state.value.sleepAtMs)
        assertFalse(player.state.value.isPlaying)
    }

    @Test
    fun offCancelsAPendingTimer() {
        val player = PlayerController()
        player.setSleepTimer(60_000)
        player.setSleepTimer(null)
        assertNull(player.state.value.sleepAtMs)
        assertFalse(player.state.value.sleepAfterSong)
    }

    @Test
    fun endOfSongReplacesATimedTimer() {
        val player = PlayerController()
        player.setSleepTimer(60_000)
        player.setSleepAfterSong()
        assertNull(player.state.value.sleepAtMs)
        assertTrue(player.state.value.sleepAfterSong)
        // A timed choice afterwards replaces it again.
        player.setSleepTimer(60_000)
        assertFalse(player.state.value.sleepAfterSong)
        assertEquals(true, player.state.value.sleepAtMs != null)
    }
}
