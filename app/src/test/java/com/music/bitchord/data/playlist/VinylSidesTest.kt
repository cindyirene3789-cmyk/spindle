package com.music.bitchord.data.playlist

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VinylSidesTest {
    private fun song(n: Int, length: String?) =
        Song(videoId = "v$n", title = "Song $n", artist = "A", thumbnailUrl = null, durationText = length)

    @Test
    fun equalSongsSplitDownTheMiddle() {
        val songs = (1..6).map { song(it, "3:00") }
        assertEquals(3, VinylSides.splitIndex(songs))
        assertEquals(listOf("v1", "v2", "v3"), VinylSides.sideA(songs).map { it.videoId })
        assertEquals(listOf("v4", "v5", "v6"), VinylSides.sideB(songs).map { it.videoId })
    }

    @Test
    fun theSplitFollowsRunningTimeNotSongCount() {
        // One 12-minute song is as long as the four short ones after it.
        val songs = listOf(song(1, "12:00")) + (2..5).map { song(it, "3:00") }
        assertEquals(1, VinylSides.splitIndex(songs))
    }

    @Test
    fun everySongLandsOnExactlyOneSide() {
        val songs = listOf("2:10", "5:40", null, "3:33", "7:01", "1:59", "4:20").mapIndexed { i, d -> song(i, d) }
        val a = VinylSides.sideA(songs)
        val b = VinylSides.sideB(songs)
        assertEquals(songs, a + b)
        assertTrue(a.isNotEmpty() && b.isNotEmpty())
    }

    @Test
    fun noLengthsAtAllSplitsByCount() {
        val songs = (1..5).map { song(it, null) }
        assertEquals(3, VinylSides.splitIndex(songs))
    }

    @Test
    fun shortListsHaveNoSides() {
        assertFalse(VinylSides.hasSides((1..3).map { song(it, "3:00") }))
        assertTrue(VinylSides.hasSides((1..4).map { song(it, "3:00") }))
    }

    @Test
    fun readsLengths() {
        assertEquals(225, VinylSides.seconds("3:45"))
        assertEquals(3723, VinylSides.seconds("1:02:03"))
        assertNull(VinylSides.seconds("LIVE"))
        assertNull(VinylSides.seconds(null))
        assertNull(VinylSides.seconds("45"))
    }
}
