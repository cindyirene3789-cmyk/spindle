package com.cindy.spindle.desktop

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.innertube.StreamResolver
import kotlinx.coroutines.runBlocking
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FrameGrabber
import kotlin.system.exitProcess

/**
 * `Spindle --self-check`: walks the path a song takes, without a window or sound,
 * and says where it breaks. Used to test a packaged app, where a missing piece of
 * the bundled Java only shows up when it runs.
 */
fun runSelfCheck(): Nothing {
    // As in AudioEngine: FFmpeg's info log prints the stream address, which carries the listener's IP.
    org.bytedeco.ffmpeg.global.avutil.av_log_set_level(org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR)
    var failed = false
    runBlocking {
        suspend fun step(name: String, block: suspend () -> String) {
            val start = System.currentTimeMillis()
            val result = runCatching { block() }
            val took = System.currentTimeMillis() - start
            result.onSuccess { println("ok   $name ($took ms): $it") }
                .onFailure { failed = true; println("FAIL $name ($took ms): ${it::class.simpleName}: ${it.message}") }
        }
        step("home") { YtMusicRepository.home().getOrThrow().shelves.let { "${it.size} shelves, first \"${it.firstOrNull()?.title}\"" } }
        var videoId = ""
        var title = ""
        var artist = ""
        step("search") {
            val song = YtMusicRepository.searchPage("Silent Night Mariah Carey", SearchFilter.entries.first()).getOrThrow().rows
                .firstNotNullOf { (it as? SearchResult.TopTrack)?.song ?: (it as? SearchResult.Track)?.song }
            videoId = song.videoId; title = song.title; artist = song.artist
            "$title by $artist ($videoId)"
        }
        var url = ""
        step("stream") { url = StreamResolver.resolve(videoId); url.substringBefore("?").takeLast(40) }
        step("decode") {
            val headers = StreamResolver.mediaHeadersFor(url)
            val grabber = FFmpegFrameGrabber(url).apply {
                if (headers.isNotEmpty()) setOption("headers", headers.entries.joinToString("") { "${it.key}: ${it.value}\r\n" })
                sampleMode = FrameGrabber.SampleMode.SHORT
                audioChannels = 2
                sampleRate = 48_000
                start()
            }
            var samples = 0L
            while (samples < 48_000 * 2) { val frame = grabber.grabSamples() ?: break; samples += frame.samples?.firstOrNull()?.limit() ?: 0 }
            val length = grabber.lengthInTime / 1000
            grabber.stop(); grabber.release()
            "1 s of audio decoded, song is ${length / 1000} s long"
        }
        step("download") {
            // Saved and played back the way a Download button saves a song, then thrown away.
            val file = java.io.File.createTempFile("spindle-self-check", ".audio")
            try {
                val song = com.music.bitchord.data.model.Song(videoId = videoId, title = title, artist = artist, thumbnailUrl = null, fromAutoplay = false)
                val ext = file.outputStream().buffered().use { com.cindy.spindle.desktop.download.DesktopDownloads.fetchFromYouTube(song, it) {} }
                val grabber = FFmpegFrameGrabber(file.absolutePath).apply {
                    sampleMode = FrameGrabber.SampleMode.SHORT
                    audioChannels = 2
                    sampleRate = 48_000
                    start()
                }
                var samples = 0L
                while (samples < 48_000 * 2) { val frame = grabber.grabSamples() ?: break; samples += frame.samples?.firstOrNull()?.limit() ?: 0 }
                grabber.stop(); grabber.release()
                check(samples > 0) { "the saved file has no audio" }
                "${file.length() / 1024} KB saved as .$ext, 1 s played back from the file"
            } finally {
                file.delete()
            }
        }
        step("lyrics") {
            LyricsRepository.lyrics(videoId, title, artist, 219_000)?.let { "${it.lines.size} lines from ${it.source}" }
                ?: error("no lyrics found")
        }
    }
    println(if (failed) "Self-check FAILED" else "Self-check passed")
    exitProcess(if (failed) 1 else 0)
}
