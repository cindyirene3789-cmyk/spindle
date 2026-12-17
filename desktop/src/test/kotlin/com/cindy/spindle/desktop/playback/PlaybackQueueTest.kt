package com.cindy.spindle.desktop.playback

import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.RepeatModes
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackQueueTest {
    private fun song(n: Int) = Song("id$n", "Song $n", "Artist", null)
    private val five = (1..5).map(::song)

    @Test fun startsAtTheChosenSong() {
        val q = PlaybackQueue().withSongs(five, 2)
        assertEquals("id3", q.current?.videoId)
    }

    @Test fun loopCyclesOffAllOneOff() {
        var q = PlaybackQueue().withSongs(five, 0)
        assertEquals(RepeatModes.OFF, q.repeatMode)
        q = q.cycleRepeat(); assertEquals(RepeatModes.ALL, q.repeatMode)
        q = q.cycleRepeat(); assertEquals(RepeatModes.ONE, q.repeatMode)
        q = q.cycleRepeat(); assertEquals(RepeatModes.OFF, q.repeatMode)
    }

    @Test fun endOfQueueStopsWithLoopOff() {
        val q = PlaybackQueue().withSongs(five, 4)
        assertNull(q.afterCompletion())
        assertFalse(q.hasNext)
    }

    @Test fun loopAllWrapsToTheStart() {
        val q = PlaybackQueue().withSongs(five, 4).cycleRepeat()
        assertEquals("id1", q.afterCompletion()?.current?.videoId)
        assertEquals("id1", q.skipNext().current?.videoId)
        assertEquals("id5", PlaybackQueue().withSongs(five, 0).cycleRepeat().skipPrevious().current?.videoId)
    }

    @Test fun loopOneReplaysButNextStillSkips() {
        val q = PlaybackQueue().withSongs(five, 1).cycleRepeat().cycleRepeat()
        assertEquals(RepeatModes.ONE, q.repeatMode)
        assertEquals("id2", q.afterCompletion()?.current?.videoId)
        assertEquals("id3", q.skipNext().current?.videoId)
    }

    @Test fun shuffleKeepsCurrentSongFirstAndPlaysEverySongOnce() {
        val q = PlaybackQueue().withSongs(five, 2).toggleShuffle(Random(7))
        assertTrue(q.shuffle)
        assertEquals("id3", q.current?.videoId)
        assertEquals(0, q.position)
        assertEquals(five.toSet(), q.playOrder.toSet())
        assertEquals(5, q.playOrder.size)
    }

    @Test fun shuffleOffReturnsToQueuedOrderAtSameSong() {
        val shuffled = PlaybackQueue().withSongs(five, 0).toggleShuffle(Random(3)).skipNext()
        val playing = shuffled.current
        val back = shuffled.toggleShuffle()
        assertFalse(back.shuffle)
        assertEquals(playing, back.current)
        assertEquals(five, back.playOrder)
    }

    @Test fun newSongsKeepShuffleOn() {
        val q = PlaybackQueue().withSongs(five, 0).toggleShuffle(Random(1)).withSongs(five, 3, Random(2))
        assertTrue(q.shuffle)
        assertEquals("id4", q.current?.videoId)
    }

    @Test fun playNextGoesRightAfterCurrent() {
        val q = PlaybackQueue().withSongs(five, 1).playNext(song(9))
        assertEquals("id9", q.skipNext().current?.videoId)
        assertEquals(6, q.playOrder.size)
    }

    @Test fun removeAndMoveKeepCurrentSong() {
        val q = PlaybackQueue().withSongs(five, 2)
        val removed = q.removeAt(0)
        assertEquals("id3", removed.current?.videoId)
        assertEquals(listOf("id2", "id3", "id4", "id5"), removed.playOrder.map { it.videoId })
        assertEquals(q, q.removeAt(2))
        val moved = q.move(4, 0)
        assertEquals("id3", moved.current?.videoId)
        assertEquals("id5", moved.playOrder.first().videoId)
    }

    @Test fun emptyQueueIsSafe() {
        val q = PlaybackQueue()
        assertNull(q.current)
        assertNull(q.afterCompletion())
        assertEquals(q, q.skipNext())
        assertFalse(q.hasPrevious)
    }
}
