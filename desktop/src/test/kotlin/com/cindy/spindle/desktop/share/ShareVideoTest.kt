package com.cindy.spindle.desktop.share

import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.ShareClip
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShareVideoTest {
    private val red = 0xFFE5484D.toInt()

    /** A plain square standing in for a cover, so the test needs no network. */
    private fun cover(): Image {
        val bitmap = Bitmap().apply { allocPixels(ImageInfo(400, 400, ColorType.BGRA_8888, ColorAlphaType.PREMUL)) }
        Canvas(bitmap).clear(0xFF3366CC.toInt())
        return Image.makeFromBitmap(bitmap.apply { setImmutable() })
    }

    @Test
    fun everyLookMakesAPlayableSevenSecondClip() {
        val folder = createTempDirectory("spindle-share").toFile()
        // Frames saved for a person to look at, when asked for.
        val looks = System.getProperty("shareLooks")?.let(::File)?.apply { mkdirs() }
        for (medium in VinylMedium.entries) {
            for (withCover in listOf(true, false)) {
                val card = ShareCard("Let It Be", "The Beatles", "NOW SPINNING", if (withCover) cover() else null, red, medium)
                looks?.let { dir ->
                    val bitmap = Bitmap().apply { allocPixels(ImageInfo(ShareClip.WIDTH, ShareClip.HEIGHT, ColorType.BGRA_8888, ColorAlphaType.PREMUL)) }
                    ShareClipPainter(card).draw(Canvas(bitmap), 600L)
                    Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)?.bytes
                        ?.let { File(dir, "${medium.name.lowercase()}-${if (withCover) "cover" else "plain"}.png").writeBytes(it) }
                }
                if (!withCover) continue
                val out = File(folder, "${medium.name}.mp4")
                assertTrue(ShareVideo.export(card, out), "export failed for $medium")
                FFmpegFrameGrabber(out).use { video ->
                    video.start()
                    assertEquals(ShareClip.WIDTH, video.imageWidth)
                    assertEquals(ShareClip.HEIGHT, video.imageHeight)
                    var frames = 0
                    while (video.grabImage() != null) frames++
                    assertEquals(ShareVideo.FRAMES, frames, "frames in the $medium clip")
                    println("SHARE $medium codec=${video.videoCodecName} bytes=${out.length()} frames=$frames")
                }
            }
        }
        folder.deleteRecursively()
    }

    @Test
    fun fileNamesAreSafeAndNeverOverwrite() {
        val folder = createTempDirectory("spindle-names").toFile()
        val first = ShareVideo.fileFor(folder, "AC/DC: Back in Black?")
        assertEquals("AC DC Back in Black.mp4", first.name)
        first.writeText("x")
        assertEquals("AC DC Back in Black (2).mp4", ShareVideo.fileFor(folder, "AC/DC: Back in Black?").name)
        folder.deleteRecursively()
    }
}
