package com.cindy.spindle.desktop.download

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopDownloadsTest {
    private val dir: File = Files.createTempDirectory("spindle-downloads").toFile()
    private val fetches = AtomicInteger()

    @AfterTest fun cleanUp() { dir.deleteRecursively() }

    private fun song(id: String) = Song(videoId = id, title = "Song $id", artist = "Artist", thumbnailUrl = null, fromAutoplay = false)

    /** Writes the song's id as its audio, like a real fetch writes bytes, and says it is webm. */
    private val fakeFetch: suspend (Song, java.io.OutputStream, (Float) -> Unit) -> String = { s, out, progress ->
        fetches.incrementAndGet()
        out.write(s.videoId.toByteArray()); progress(1f); "webm"
    }

    private fun downloads(fetch: suspend (Song, java.io.OutputStream, (Float) -> Unit) -> String = fakeFetch) =
        DesktopDownloads(dir, fetch)

    private fun DesktopDownloads.awaitSaved(count: Int) = runBlocking {
        withTimeout(5_000) {
            saved.first { it.size == count }
            progress.first { p -> p.values.none { it == DownloadProgress.Queued || it is DownloadProgress.Running } }
        }
    }

    private fun album(id: String, vararg songs: String) = SavedCollection(id, "Album $id", null, album = true, videoIds = songs.toList())

    @Test
    fun albumSongsAreSavedAsWholeFilesAndListedAfterARestart() {
        val d = downloads()
        d.download(listOf(song("a"), song("b")), album("x", "a", "b"))
        d.awaitSaved(2)
        assertEquals("a", d.fileFor("a")!!.readText())
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".part") })

        val reopened = downloads()
        assertEquals(setOf("a", "b"), reopened.saved.value.keys)
        assertEquals(listOf("x"), reopened.collections.value.map { it.id })
    }

    @Test
    fun songsAlreadySavedAreNotFetchedAgain() {
        val d = downloads()
        d.download(listOf(song("a")), album("x", "a"))
        d.awaitSaved(1)
        d.download(listOf(song("a"), song("b")), album("y", "a", "b"))
        d.awaitSaved(2)
        assertEquals(2, fetches.get())
    }

    @Test
    fun aFileDeletedOutsideTheAppIsNoLongerSaved() {
        val d = downloads()
        d.download(listOf(song("a")))
        d.awaitSaved(1)
        d.fileFor("a")!!.delete()
        assertNull(d.fileFor("a"))
        assertTrue(downloads().saved.value.isEmpty())
    }

    @Test
    fun removingAnAlbumKeepsSongsAnotherDownloadStillNeeds() {
        val d = downloads()
        d.download(listOf(song("a"), song("b")), album("x", "a", "b"))
        d.download(listOf(song("b"), song("c")), album("y", "b", "c"))
        d.download(listOf(song("d")))
        d.download(listOf(song("d")), album("z", "d"))
        d.awaitSaved(4)

        d.removeCollection("x")
        assertNull(d.fileFor("a"))
        assertNotNull(d.fileFor("b"), "still part of album y")

        d.removeCollection("z")
        assertNotNull(d.fileFor("d"), "downloaded on its own too")
        assertEquals(listOf("y"), d.collections.value.map { it.id })
    }

    @Test
    fun aFailedSongLeavesNoFileAndTheRestCarryOn() {
        val d = downloads { s, out, progress ->
            if (s.videoId == "bad") { out.write(1); error("stream refused") }
            out.write(2); progress(1f); "m4a"
        }
        d.download(listOf(song("bad"), song("good")), album("x", "bad", "good"))
        d.awaitSaved(1)
        runBlocking { withTimeout(5_000) { d.progress.first { it["bad"] == DownloadProgress.Failed } } }
        assertNull(d.fileFor("bad"))
        assertFalse(File(dir, "bad.part").exists())
        assertTrue(d.fileFor("good")!!.name.endsWith(".m4a"))
    }

    @Test
    fun aHalfWrittenFileFromAClosedAppIsCleanedUp() {
        File(dir, "a.part").writeText("half")
        downloads()
        assertFalse(File(dir, "a.part").exists())
    }

    @Test
    fun removingAnAlbumWhileItDownloadsStopsTheRestAndKeepsNothing() {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val d = downloads { s, out, progress ->
            fetches.incrementAndGet()
            gate.await()
            out.write(s.videoId.toByteArray()); progress(1f); "webm"
        }
        d.download(listOf(song("a"), song("b"), song("c")), album("x", "a", "b", "c"))
        runBlocking { withTimeout(5_000) { d.progress.first { it["a"] is DownloadProgress.Running } } }
        d.removeCollection("x")
        gate.complete(Unit)
        runBlocking { withTimeout(5_000) { d.progress.first { it.isEmpty() } } }
        assertTrue(d.saved.value.isEmpty())
        assertEquals(1, fetches.get(), "only the song already on its way was fetched")
        assertTrue(dir.listFiles()!!.none { it.extension == "webm" }, "the song that landed after removal is deleted")
    }

    @Test
    fun aSongFileTheListDoesNotKnowIsClearedAtStart() {
        val d = downloads()
        d.download(listOf(song("a")))
        d.awaitSaved(1)
        File(dir, "zz.webm").writeText("left by a removal Windows couldn't finish")
        val reopened = downloads()
        assertFalse(File(dir, "zz.webm").exists())
        assertNotNull(reopened.fileFor("a"))
    }
}
