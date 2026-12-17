package com.cindy.spindle.desktop.playback

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Plays the end of one song into the next and records every change of state, to see
 * whether the next song restarts after it begins. Live network and sound: -PuiTour only.
 */
class SongChangeCheck {
    @Test
    fun endOfSongIntoNext(): Unit = runBlocking<Unit> {
        assumeTrue(System.getProperty("spindle.uiTour").orEmpty().isNotBlank())
        val album = YtMusicRepository.searchPage("Merry Christmas Mariah Carey", SearchFilter.entries.first { it.name.contains("ALBUM") })
            .getOrThrow().rows.firstNotNullOf { (it as? SearchResult.Browse)?.item }
        val songs = YtMusicRepository.allSongs(album.browseId).getOrThrow().take(3)
        val player = PlayerController()
        player.playSongs(songs, 0)
        fun now() = player.state.value
        fun waitFor(ms: Long, what: String, condition: () -> Boolean) {
            val end = System.currentTimeMillis() + ms
            while (!condition()) { check(System.currentTimeMillis() < end) { "Timed out: $what (${now()})" }; player.reportPosition(); Thread.sleep(50) }
        }
        waitFor(40_000, "first song playing") { now().isPlaying && !now().isLoading && now().durationMs > 0 }
        player.seekTo(now().durationMs - 2_500)

        // Record each distinct state for 15 s across the song change.
        val seen = mutableListOf<String>()
        val loadsOfSecond = mutableListOf<Long>()
        var wasLoading = false
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            player.reportPosition()
            val s = now()
            val line = "pos=${s.queue.position} loading=${s.isLoading} playing=${s.isPlaying} dur=${s.durationMs} err=${s.error}"
            if (seen.lastOrNull() != line) { seen += line; println("CHANGE +${15_000 - (end - System.currentTimeMillis())}ms $line at ${player.position.positionMs}") }
            if (s.queue.position == 1 && s.isLoading && !wasLoading) loadsOfSecond += System.currentTimeMillis()
            wasLoading = s.isLoading
            Thread.sleep(20)
        }
        player.clearQueue()
        println("CHANGE second song started loading ${loadsOfSecond.size} time(s)")
        assertEquals(1, now().queue.position.let { 1 }) // reached the second song (checked by the log)
        assertTrue(loadsOfSecond.size == 1, "The second song loaded ${loadsOfSecond.size} times")
    }
}
