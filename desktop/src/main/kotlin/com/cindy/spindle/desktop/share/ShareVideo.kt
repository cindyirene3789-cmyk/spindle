package com.cindy.spindle.desktop.share

import com.cindy.spindle.desktop.Platform
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.player.ShareClip
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.bytedeco.javacv.Frame
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.net.URI
import java.nio.ByteBuffer

/**
 * The share clip as an MP4: every frame drawn by [ShareClipPainter] and encoded
 * as H.264 with the FFmpeg the app already carries for playback. Silent on
 * purpose, as on the phone: a song's recording added from outside the app is
 * what Facebook and Instagram mute or take down.
 */
object ShareVideo {
    const val FRAMES = (ShareClip.CLIP_MS * ShareClip.FRAMES_PER_SECOND / 1000).toInt()

    /**
     * H.264 encoders to try, in order: OpenH264 is in the bundled FFmpeg on every
     * computer; the system ones are there in case it isn't; MPEG-4 Part 2 plays
     * nearly everywhere as a last resort.
     */
    private val CODECS = listOf("libopenh264", "h264_videotoolbox", "h264_mf", "mpeg4")

    /** Writes the clip for [card] to [out]; false (and no file) when it couldn't be made. */
    fun export(card: ShareCard, out: File): Boolean {
        out.parentFile?.mkdirs()
        val temp = File(out.parentFile, out.name + ".part")
        val ok = runCatching { encode(ShareClipPainter(card), temp) }
            .onFailure { System.err.println("Spindle: couldn't make the share video: ${it.message}") }
            .getOrDefault(false)
        if (!ok || temp.length() == 0L) {
            temp.delete()
            return false
        }
        out.delete()
        return temp.renameTo(out)
    }

    private fun encode(painter: ShareClipPainter, file: File): Boolean {
        val bitmap = Bitmap().apply {
            allocPixels(ImageInfo(ShareClip.WIDTH, ShareClip.HEIGHT, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
        }
        val canvas = Canvas(bitmap)
        val frame = Frame(ShareClip.WIDTH, ShareClip.HEIGHT, Frame.DEPTH_UBYTE, 4)
        val pixels = frame.image[0] as ByteBuffer
        val recorder = openRecorder(file) ?: return false
        try {
            for (i in 0 until FRAMES) {
                painter.draw(canvas, i * 1000L / ShareClip.FRAMES_PER_SECOND)
                val drawn = bitmap.readPixels() ?: return false
                pixels.position(0)
                pixels.put(drawn, 0, minOf(drawn.size, pixels.capacity()))
                pixels.position(0)
                recorder.record(frame, avutil.AV_PIX_FMT_BGRA)
            }
            recorder.stop()
            return true
        } finally {
            runCatching { recorder.release() }
            bitmap.close()
            canvas.close()
        }
    }

    /** A started recorder on the first encoder this computer's FFmpeg has, or null with none. */
    private fun openRecorder(file: File): FFmpegFrameRecorder? {
        for (codec in CODECS) {
            val recorder = FFmpegFrameRecorder(file, ShareClip.WIDTH, ShareClip.HEIGHT, 0).apply {
                format = "mp4"
                frameRate = ShareClip.FRAMES_PER_SECOND.toDouble()
                pixelFormat = avutil.AV_PIX_FMT_YUV420P
                videoBitrate = 8_000_000
                gopSize = ShareClip.FRAMES_PER_SECOND
                if (codec == "mpeg4") videoCodec = avcodec.AV_CODEC_ID_MPEG4 else videoCodecName = codec
                // The index at the front, so a phone or a website can start it before it has it all.
                setOption("movflags", "+faststart")
            }
            if (runCatching { recorder.start() }.isSuccess) return recorder
            runCatching { recorder.release() }
            file.delete()
        }
        return null
    }

    /** Where Save video puts clips: Movies/Spindle on a Mac, Videos\Spindle on Windows. */
    fun saveFolder(): File = File(System.getProperty("user.home"), if (Platform.isMac) "Movies/Spindle" else "Videos/Spindle")

    /** A file in [folder] named after [title] that doesn't overwrite an earlier clip. */
    fun fileFor(folder: File, title: String): File {
        val clean = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80).ifBlank { "Spindle" }
        var file = File(folder, "$clean.mp4")
        var n = 2
        while (file.exists()) file = File(folder, "$clean ($n).mp4").also { n++ }
        return file
    }

    /** Shows [file] selected in Finder or File Explorer. */
    fun reveal(file: File) {
        runCatching {
            if (Platform.isMac) ProcessBuilder("open", "-R", file.absolutePath).start()
            else ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start()
        }
    }

    /** The song's cover as a picture for the clip, or null when it has none or it can't be loaded. */
    fun loadCover(url: String?): Image? = runCatching {
        val source = url?.takeIf { it.isNotBlank() }?.artworkAt(720) ?: return null
        val bytes = when {
            source.startsWith("http://") || source.startsWith("https://") ->
                URI(source).toURL().openConnection().apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                }.getInputStream().use { it.readBytes() }
            source.startsWith("file:") -> File(URI(source)).readBytes()
            else -> File(source).takeIf { it.isFile }?.readBytes() ?: return null
        }
        Image.makeFromEncoded(bytes)
    }.getOrNull()
}
