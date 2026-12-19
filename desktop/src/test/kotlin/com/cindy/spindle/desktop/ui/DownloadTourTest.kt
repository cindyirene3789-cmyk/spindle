package com.cindy.spindle.desktop.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cindy.spindle.desktop.DesktopPlayerHost
import com.cindy.spindle.desktop.download.DesktopDownloads
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.ui.player.PlayerPlatform
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * Downloads a real album the way a listener does (its page, the Download button),
 * then shuts the app off from the internet and plays it from Library. Pictures of
 * each step go to -PuiTour=<folder>; skipped otherwise.
 */
@OptIn(ExperimentalTestApi::class)
class DownloadTourTest {

    private val outDir = System.getProperty("spindle.uiTour").orEmpty()

    @Test
    fun downloadAnAlbumAndPlayItOffline() {
        assumeTrue("Download tour runs only with -PuiTour", outDir.isNotBlank())
        // Installed before the app's web client is made, which keeps the selector it finds; flipped later to go offline.
        var offline = false
        val normalProxies = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI?) = listOf(if (offline) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 9)) else Proxy.NO_PROXY)
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) {}
        })
        val out = File(outDir).apply { mkdirs() }
        // The test task points the app's downloads at a scratch folder (spindle.downloadsDir).
        val scratch = File(System.getProperty("spindle.downloadsDir"))
        val settings = DesktopSettings(File.createTempFile("spindle-dl-tour", ".json").apply { delete() })
        val player = PlayerController()
        val host = DesktopPlayerHost(settings, player)
        PlayerPlatform.install(host)
        com.music.bitchord.ui.AppUi.install(com.cindy.spindle.desktop.DesktopAppUiHost)

        val album = runBlocking {
            YtMusicRepository.searchPage("Merry Christmas Mariah Carey", SearchFilter.ALBUMS).getOrThrow().rows
                .firstNotNullOf { (it as? SearchResult.Browse)?.item }
        }
        println("DLTOUR album ${album.title} ${album.browseId}")

        try { runDesktopComposeUiTest(width = 1280, height = 840, testTimeout = 10.minutes) {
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
                println("DLTOUR saved $name.png")
            }
            fun click(label: String) = onAllNodes(hasText(label) and hasClickAction() and !hasSetTextAction()).onFirst().performClick()
            fun shown(label: String) = onAllNodes(hasText(label, substring = true)).fetchSemanticsNodes().isNotEmpty()

            settle(1_000)
            DesktopNav.requests.tryEmit(Page.Browse(album.browseId, album.title, album.thumbnailUrl, browseTypeOf(album.browseId)))
            waitFor(30_000, "the album's Download button") { shown("Download") }
            settle(2_500)
            shot("d1-album")

            click("Download")
            waitFor(10_000, "downloading to start") { shown("Downloading") }
            settle(1_500)
            shot("d2-downloading")

            val downloads = DesktopDownloads.shared
            waitFor(180_000, "the album to finish") { shown("Downloaded") }
            settle(1_000)
            shot("d3-downloaded")
            val saved = downloads.saved.value
            println("DLTOUR saved ${saved.size} songs, ${saved.values.sumOf { it.bytes } / 1024} KB, failed=${downloads.progress.value.size}")
            assertTrue(saved.isNotEmpty(), "nothing was saved")

            // From here the app can't reach the internet: every connection it makes is refused.
            offline = true
            com.music.bitchord.data.Http.client.connectionPool.evictAll()
            val reachable = runCatching {
                com.music.bitchord.data.Http.client.newCall(okhttp3.Request.Builder().url("https://music.youtube.com/").build()).execute().close()
            }.isSuccess
            println("DLTOUR internet reachable after blocking: $reachable")
            assertTrue(!reachable, "the offline switch did not cut the connection")

            DesktopNav.requests.tryEmit(Page.Library)
            waitFor(10_000, "Library's Downloads") { shown("All downloaded songs") }
            settle(1_500)
            shot("d4-library")

            click(album.title)
            waitFor(10_000, "the downloaded album page") { shown("plays without internet") }
            settle(1_500)
            click("Play")
            runCatching { waitFor(30_000, "playing offline") { player.state.value.isPlaying && player.position.positionMs > 3_000 } }
                .onFailure { println("DLTOUR offline play stuck: ${player.state.value}"); shot("d5-stuck"); throw it }
            println("DLTOUR playing offline: ${player.state.value.song?.title} at ${player.position.positionMs} ms of ${player.state.value.durationMs}")
            shot("d5-playing-offline")
        } } finally {
            ProxySelector.setDefault(normalProxies)
            scratch.deleteRecursively()
        }
    }
}
