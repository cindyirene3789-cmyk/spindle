package com.cindy.spindle.desktop.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cindy.spindle.desktop.DesktopAppUiHost
import com.cindy.spindle.desktop.DesktopPlayerHost
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.player.PlayerPlatform
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * Proves the record and the cassette reels turn while a song plays, with the window
 * active and with it visible behind another app. A still picture can't show motion,
 * so this compares two pictures of the artwork a second apart. Live network and
 * sound: runs only with -PuiTour=<folder>.
 */
@OptIn(ExperimentalTestApi::class)
class SpinCheck {

    private val outDir = System.getProperty("spindle.uiTour").orEmpty()

    /** The window as macOS reports it: RESUMED while active, STARTED while behind another app. */
    private class FakeWindow : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun recordAndReelsTurn() {
        assumeTrue(outDir.isNotBlank())
        val out = File(outDir).apply { mkdirs() }
        val settings = DesktopSettings(File.createTempFile("spindle-spin", ".json").apply { delete() })
        val player = PlayerController()
        val host = DesktopPlayerHost(settings, player)
        PlayerPlatform.install(host)
        AppUi.install(DesktopAppUiHost)
        val song = runBlocking {
            YtMusicRepository.searchPage("Silent Night Mariah Carey", SearchFilter.entries.first()).getOrThrow().rows
                .firstNotNullOf { (it as? SearchResult.TopTrack)?.song ?: (it as? SearchResult.Track)?.song }
        }
        val window = FakeWindow()
        val results = mutableListOf<Spin>()

        runDesktopComposeUiTest(width = 1280, height = 840, testTimeout = 5.minutes) {
            mainClock.autoAdvance = false
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides window) {
                    SpindleTheme { SpindleApp(settings, player, host) }
                }
            }
            fun frames(ms: Long) { var t = 0L; while (t < ms) { mainClock.advanceTimeBy(16); Thread.sleep(4); t += 16 } }
            fun waitFor(ms: Long, what: String, condition: () -> Boolean) {
                val end = System.currentTimeMillis() + ms
                while (!condition()) { check(System.currentTimeMillis() < end) { "Timed out: $what" }; frames(100) }
            }
            fun grab(): BufferedImage = onRoot().captureToImage().toAwtImage()
            /** Sampled artwork-area pixels that changed over one second of frames. */
            fun motion(name: String): Int {
                frames(1_500)
                val a = grab()
                frames(1_000)
                val b = grab()
                ImageIO.write(a, "png", File(out, "$name-a.png")); ImageIO.write(b, "png", File(out, "$name-b.png"))
                // The artwork sits in the left half of a wide window; the lyrics and controls are on the right.
                var changed = 0
                for (y in 80 until a.height - 80 step 2) for (x in 0 until a.width * 45 / 100 step 2) {
                    val p = a.getRGB(x, y); val q = b.getRGB(x, y)
                    val d = maxOf(abs((p shr 16 and 255) - (q shr 16 and 255)), abs((p shr 8 and 255) - (q shr 8 and 255)), abs((p and 255) - (q and 255)))
                    if (d > 24) changed++
                }
                return changed
            }

            player.playSongs(listOf(song), 0)
            waitFor(60_000, "playing") { player.state.value.isPlaying && player.position.positionMs > 1_500 }
            onNode(hasContentDescription("Open the player")).performClick()
            frames(1_500)

            // Compose for Desktop: RESUMED while focused, STARTED behind another app, CREATED minimised.
            for ((label, state) in listOf("active" to Lifecycle.State.RESUMED, "behind" to Lifecycle.State.STARTED, "minimised" to Lifecycle.State.CREATED)) {
                window.registry.currentState = state
                settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.RECORD))
                settings.setLayout(NowPlayingLayout.VINYL)
                val vinyl = motion("vinyl-$label")
                settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.CASSETTE))
                val cassette = motion("cassette-$label")
                settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.REEL))
                val reel = motion("reel-$label")
                println("SPIN window $label: vinyl $vinyl px, cassette $cassette px, reel $reel px changed (playing=${player.state.value.isPlaying} at ${player.position.positionMs} ms)")
                results += Spin(label, vinyl, cassette, reel)
            }
        }
        player.clearQueue()
        settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = VinylMedium.RECORD))
        // The record covers far more pixels than the two small cassette hubs, hence the separate bars.
        val (active, behind, minimised) = results
        for (spin in listOf(active, behind)) {
            assertTrue(spin.vinyl >= 1_000 && spin.cassette >= 60 && spin.reel >= 1_000, "Not turning with the window ${spin.label}: $results")
        }
        assertTrue(minimised.vinyl < 200, "The record kept turning while minimised: $results")
    }

    private data class Spin(val label: String, val vinyl: Int, val cassette: Int, val reel: Int)
}
