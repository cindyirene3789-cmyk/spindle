package com.cindy.spindle.desktop.playback

import com.music.bitchord.data.lyrics.LyricsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertNotNull

/** Times a real lyrics lookup from the Mac. Live network, so it runs only with -PuiTour. */
class LyricsLookupCheck {
    @Test
    fun silentNight(): Unit = runBlocking<Unit> {
        assumeTrue(System.getProperty("spindle.uiTour").orEmpty().isNotBlank())
        val start = System.currentTimeMillis()
        val result = LyricsRepository.lyrics("r-HmGddvfmI", "Silent Night", "Mariah Carey", 219_301, "Merry Christmas")
        val took = System.currentTimeMillis() - start
        println("LYRICS took=${took}ms source=${result?.source} lines=${result?.lines?.size} synced=${result?.lines?.any { it.timeMs > 0 }}")
        println("LYRICS first=${result?.lines?.firstOrNull { it.text.isNotBlank() }?.text}")
        assertNotNull(result)
    }
}
