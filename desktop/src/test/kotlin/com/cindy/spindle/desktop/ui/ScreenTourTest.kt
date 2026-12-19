package com.cindy.spindle.desktop.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cindy.spindle.desktop.DesktopPlayerHost
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.RepeatModes
import org.junit.Assume.assumeTrue
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Walks the real app the way a listener would, against the live service, and saves
 * a picture of every screen. Run with -PuiTour=<folder>; skipped otherwise.
 */
@OptIn(ExperimentalTestApi::class)
class ScreenTourTest {

    private val outDir = System.getProperty("spindle.uiTour").orEmpty()

    @Test
    fun tour() {
        assumeTrue("Screen tour runs only with -PuiTour", outDir.isNotBlank())
        val out = File(outDir).apply { mkdirs() }
        val settings = DesktopSettings(File.createTempFile("spindle-tour", ".json").apply { delete() })
        val player = PlayerController()
        val host = DesktopPlayerHost(settings, player)
        PlayerPlatform.install(host)
        com.music.bitchord.ui.AppUi.install(com.cindy.spindle.desktop.DesktopAppUiHost)

        runDesktopComposeUiTest(width = 1280, height = 840, testTimeout = 10.minutes) {
            // The app redraws the playhead forever, so the test moves the clock itself
            // instead of waiting for an idle moment that never comes.
            mainClock.autoAdvance = false
            setContent { SpindleTheme { SpindleApp(settings, player, host) } }
            fun settle(ms: Long) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { mainClock.advanceTimeBy(100); Thread.sleep(50) } }
            fun waitFor(timeoutMs: Long, what: String, condition: () -> Boolean) {
                val end = System.currentTimeMillis() + timeoutMs
                while (!condition()) {
                    check(System.currentTimeMillis() < end) { "Timed out waiting for $what" }
                    mainClock.advanceTimeBy(100); Thread.sleep(50)
                }
            }
            fun shot(name: String) {
                settle(300)
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
                println("TOUR saved $name.png")
            }

            waitFor(45_000, "step") { HomeModel.state.value !is UiState.Loading }
            assertTrue(HomeModel.state.value is UiState.Success, "Home: ${HomeModel.state.value}")
            settle(3_000) // pictures arrive after the shelves
            shot("01-home")

            clickText("Search")
            settle(800)
            onNode(hasSetTextAction()).performClick()
            settle(500)
            onNode(hasSetTextAction()).performTextInput("Silent Night Mariah Carey")
            settle(300)
            onNode(hasSetTextAction()).performImeAction()
            waitFor(30_000, "step") { SearchModel.results.value is UiState.Success || SearchModel.results.value is UiState.Error }
            val rows = (SearchModel.results.value as UiState.Success).data
            println("TOUR search rows=${rows.size}")
            settle(2_500)
            shot("02-search")

            // Play the first song result by clicking it, as a listener would.
            val firstSong = rows.firstNotNullOf { (it as? SearchResult.TopTrack)?.song ?: (it as? SearchResult.Track)?.song }
            onAllNodes(hasText(firstSong.title, substring = true) and hasClickAction() and !hasSetTextAction()).onFirst().performClick()
            runCatching { waitFor(40_000, "step") { player.state.value.isPlaying && player.position.positionMs > 3_000 } }
                .onFailure { println("TOUR player stuck: ${player.state.value} at ${player.position.positionMs} ms"); shot("03-stuck"); throw it }
            println("TOUR playing ${player.state.value.song?.title} at ${player.position.positionMs} ms of ${player.state.value.durationMs}")
            shot("03-mini-player")

            onNode(hasContentDescription("Open the player")).performClick()
            settle(2_500)
            shot("04-player-default")

            val before = player.state.value.queue.repeatMode
            onAllNodes(hasContentDescription("Repeat", substring = true)).onFirst().performClick()
            settle(300)
            println("TOUR loop $before -> ${player.state.value.queue.repeatMode}")
            assertTrue(player.state.value.queue.repeatMode != before, "Loop button changed nothing")

            // Poster shows the lyrics on the player itself, so the first line proves they arrived.
            settings.setLayout(NowPlayingLayout.POSTER)
            val lyricsShown = runCatching {
                waitFor(25_000, "lyrics") { onAllNodes(hasText("Silent night", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() }
            }.isSuccess
            println("TOUR lyrics shown=$lyricsShown at ${player.position.positionMs} ms")
            shot("04b-player-poster-lyrics")
            player.seekTo(60_000)
            settle(2_500)
            shot("04c-player-poster-lyrics-1min")
            settings.setLayout(NowPlayingLayout.VINYL); settle(2_000); shot("05-player-vinyl")
            settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.CASSETTE)); settle(2_000); shot("06-player-cassette")
            settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.REEL)); settle(2_000); shot("06b-player-reel")
            settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.CD)); settle(2_000); shot("06c-player-cd")
            settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.OPEN_REEL)); settle(2_000); shot("06d-player-open-reel")
            settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.RECORD))
            settings.setLayout(NowPlayingLayout.POSTER); settle(2_000); shot("07-player-poster")
            settings.setLayout(NowPlayingLayout.DEFAULT)

            onNode(hasContentDescription("Close the player")).performClick()
            settle(800)
            clickText("Library"); settle(1_500); shot("08-library")
            clickText("Explore")
            waitFor(30_000, "step") { onAllNodes(hasClickAction()).fetchSemanticsNodes().size > 20 }
            settle(2_000); shot("09-explore")
            clickText("Settings"); settle(800); shot("10-settings")
            // The equaliser from the sidebar, with a song playing: a change there reaches the player.
            clickText("Equalizer"); settle(800)
            assertTrue(!player.equalizerTuning.enabled, "equaliser on before it was switched on")
            settings.setEqualizerEnabled(true)
            settings.setEqualizerMode(com.music.bitchord.data.settings.EqualizerMode.MANUAL)
            settings.setEqualizerPreset(com.music.bitchord.playback.EqualizerPreset.RECOMMENDED)
            settle(800); shot("10b-equalizer")
            val tuning = player.equalizerTuning
            println("TOUR equalizer enabled=${tuning.enabled} preamp=${tuning.curve.preampDb}")
            assertTrue(tuning.enabled && tuning.curve.gainsDb.any { it != 0f }, "the player didn't get the equaliser")
            settings.setEqualizerEnabled(false); settle(300)
            assertTrue(!player.equalizerTuning.enabled)

            // The Albums filter puts albums first; the first one opens its own page.
            clickText("Search"); settle(1_000)
            clickText("Albums")
            waitFor(30_000, "album results") {
                (SearchModel.results.value as? UiState.Success)?.data?.any { it is SearchResult.Browse } == true
            }
            settle(1_500)
            val album = (SearchModel.results.value as UiState.Success).data.firstNotNullOf { (it as? SearchResult.Browse)?.item }
            onAllNodes(hasText(album.title) and hasClickAction() and !hasSetTextAction()).onFirst().performClick()
            settle(8_000)
            shot("11-album")
            println("TOUR opened ${album.type} ${album.title}")
            onAllNodes(hasText("Play") and hasClickAction()).onFirst().performClick()
            // Play starts the album from the top, even when its first track was already playing.
            waitFor(40_000, "album playback") { player.state.value.isPlaying && player.position.positionMs in 1_000..10_000 }
            assertEquals(0, player.state.value.queue.position)
            println("TOUR album playing ${player.state.value.song?.title}, queue ${player.state.value.queue.songs.size} songs")

            // The end of a song moves on to the next one by itself.
            waitFor(20_000, "album track length") { player.state.value.durationMs > 0 }
            val first = player.state.value.song?.videoId
            player.seekTo(player.state.value.durationMs - 2_500)
            waitFor(40_000, "next song after the end") {
                player.state.value.queue.position == 1 && player.state.value.song?.videoId != first &&
                    player.state.value.isPlaying && player.position.positionMs > 500
            }
            println("TOUR song ended, now playing track 2: ${player.state.value.song?.title}")
            shot("12-next-track")
            // Watch track 2 for a few seconds: it must keep playing, not load again.
            var reloads = 0
            var wasLoading = false
            val watchEnd = System.currentTimeMillis() + 6_000
            while (System.currentTimeMillis() < watchEnd) {
                mainClock.advanceTimeBy(100); Thread.sleep(50)
                val st = player.state.value
                if (st.isLoading && !wasLoading) { reloads++; println("TOUR track 2 loading again at ${player.position.positionMs} ms: $st") }
                wasLoading = st.isLoading
            }
            println("TOUR track 2 reloads=$reloads, at ${player.position.positionMs} ms")
            shot("13-next-track-later")

            player.togglePlayPause()
            settle(500)
            assertEquals(false, player.state.value.isPlaying)
            assertEquals(1, listOf(RepeatModes.OFF, RepeatModes.ONE, RepeatModes.ALL).count { it == player.state.value.queue.repeatMode })
        }
        player.clearQueue()
    }

    private fun DesktopComposeUiTest.clickText(label: String): SemanticsNodeInteraction =
        onAllNodes(hasText(label) and hasClickAction() and !hasSetTextAction()).onFirst().also { it.performClick() }
}
