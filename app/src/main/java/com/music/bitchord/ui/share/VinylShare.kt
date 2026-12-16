package com.music.bitchord.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import com.music.bitchord.ui.player.FRAME_RATE
import com.music.bitchord.ui.player.SHARE_FOLDER
import com.music.bitchord.ui.player.exportOverlayVideo
import com.music.bitchord.ui.replay.Fonts
import com.music.bitchord.ui.replay.drawLogo
import com.music.bitchord.ui.replay.ellipsised
import com.music.bitchord.ui.replay.loadBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The clip is a story: 9:16 at 1080p, the size Facebook and Instagram take. */
internal const val VINYL_W = 1080
internal const val VINYL_H = 1920

/** One turn of the record: 33⅓ rpm. */
internal const val VINYL_TURN_MS = 1_800L

/** Four whole turns, so the story loops without a jump. Under Facebook's 20 s. */
internal const val VINYL_CLIP_MS = VINYL_TURN_MS * 4

/** How far round the record is at [ms], in degrees, 0 until just under 360. */
internal fun vinylAngleAt(ms: Long): Float =
    (Math.floorMod(ms, VINYL_TURN_MS) * 360f) / VINYL_TURN_MS

/** What the clip shows: the song, its cover and the words drawn on it. */
internal class VinylCard(
    val title: String,
    val artist: String,
    /** The line above the record, already in the listener's language. */
    val eyebrow: String,
    val cover: Bitmap?,
    /** The record's colour, as ARGB: the background's tint and the record's centre. */
    val colour: Int,
    /** A cassette with turning reels in the record's place. */
    val cassette: Boolean = false,
)

/**
 * Draws the clip's frames: the same drawing for the screen's preview and for
 * every frame of the video, so what is shown is what is shared. Everything that
 * doesn't turn is drawn once into [base]; each frame copies it and lays the
 * turning record and the still sheen over it. With a cover the record is a
 * picture disc: the song's own artwork, spinning, with grooves pressed over it.
 */
internal class VinylFramePainter(context: Context, val card: VinylCard) {
    private val vinyl = card.colour
    private val base = Bitmap.createBitmap(VINYL_W, VINYL_H, Bitmap.Config.ARGB_8888)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = 0x59FFFFFF
    }
    private val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0x29000000
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = 0x66000000
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val labelMatrix = Matrix()
    private val arcBox = RectF(
        DISC_X - DISC_R * 0.8f, DISC_Y - DISC_R * 0.8f,
        DISC_X + DISC_R * 0.8f, DISC_Y + DISC_R * 0.8f,
    )

    init {
        drawBase(context, Canvas(base))
        card.cover?.let { cover ->
            labelPaint.shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
    }

    /** The frame at [ms] into the clip, on [canvas] at 1080×1920. */
    fun draw(canvas: Canvas, ms: Long) {
        canvas.drawBitmap(base, 0f, 0f, null)
        if (card.cassette) {
            drawCassetteReels(canvas, ms)
            return
        }
        val shader = labelPaint.shader
        if (shader != null) {
            val cover = card.cover!!
            // The cover cropped to a square, filling the whole disc, turned with it.
            val side = minOf(cover.width, cover.height).toFloat()
            val scale = DISC_R * 2f / side
            labelMatrix.reset()
            labelMatrix.postTranslate(-cover.width / 2f, -cover.height / 2f)
            labelMatrix.postScale(scale, scale)
            labelMatrix.postRotate(vinylAngleAt(ms))
            labelMatrix.postTranslate(DISC_X, DISC_Y)
            shader.setLocalMatrix(labelMatrix)
            canvas.drawCircle(DISC_X, DISC_Y, DISC_R, labelPaint)
            drawGrooves(canvas, groove)
            canvas.drawCircle(DISC_X, DISC_Y, DISC_R - rim.strokeWidth / 2f, rim)
            // A small centre in the record's own colour, round the spindle hole.
            fill.color = vinyl
            canvas.drawCircle(DISC_X, DISC_Y, CENTRE_R, fill)
        } else {
            fill.color = ColorUtils.blendARGB(vinyl, 0xFF000000.toInt(), 0.55f)
            canvas.drawCircle(DISC_X, DISC_Y, LABEL_R, fill)
        }
        fill.color = 0xFF0B0B0B.toInt()
        canvas.drawCircle(DISC_X, DISC_Y, HOLE_R, fill)
        // Light catching the grooves. It stays put while the record turns
        // under it, as it would on a real turntable.
        canvas.drawArc(arcBox, 200f, 34f, false, sheen)
        canvas.drawArc(arcBox, 20f, 34f, false, sheen)
    }

    private fun drawBase(context: Context, canvas: Canvas) {
        val top = ColorUtils.blendARGB(vinyl, 0xFF000000.toInt(), 0.62f)
        fill.shader = LinearGradient(0f, 0f, 0f, VINYL_H.toFloat(), top, 0xFF0B0B0B.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, VINYL_W.toFloat(), VINYL_H.toFloat(), fill)
        fill.shader = null

        val type = Fonts(context)
        val eyebrow = type.label(40f, 0xB3FFFFFF.toInt(), tracking = 0.22f).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(card.eyebrow, VINYL_W / 2f, 330f, eyebrow)

        // Without a cover the record is plain coloured vinyl, which never turns visibly
        // except at its label, so it can be drawn once here.
        if (card.cassette) {
            drawCassetteShell(canvas)
        } else if (card.cover == null) {
            fill.color = vinyl
            canvas.drawCircle(DISC_X, DISC_Y, DISC_R, fill)
            drawGrooves(canvas, groove)
        }

        val width = VINYL_W - MARGIN * 2
        val title = type.heading(76f, 0xFFFFFFFF.toInt()).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(ellipsised(card.title, title, width), VINYL_W / 2f, 1470f, title)
        val artist = type.body(50f, 0xB3FFFFFF.toInt()).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(ellipsised(card.artist, artist, width), VINYL_W / 2f, 1550f, artist)

        // The Spindle mark and its name, centred together at the foot.
        val name = type.label(42f, 0xE6FFFFFF.toInt(), tracking = 0.02f)
        val total = LOGO_W + LOGO_GAP + name.measureText(BRAND)
        val left = (VINYL_W - total) / 2f
        drawLogo(canvas, context, right = left + LOGO_W, baseline = FOOT_BASELINE)
        canvas.drawText(BRAND, left + LOGO_W + LOGO_GAP, FOOT_BASELINE, name)
    }

    /** The parts of the cassette that stay still: shell, screws, label (the cover), the head strip. */
    private fun drawCassetteShell(canvas: Canvas) {
        val shell = ColorUtils.blendARGB(vinyl, 0xFF000000.toInt(), 0.35f)
        val l = DISC_X - CASSETTE_W / 2f
        val t = DISC_Y - CASSETTE_H / 2f
        val r = CASSETTE_W * 0.04f
        fill.color = ColorUtils.blendARGB(shell, 0xFF000000.toInt(), 0.5f)
        canvas.drawRoundRect(l, t + 10f, l + CASSETTE_W, t + CASSETTE_H + 10f, r, r, fill)
        fill.color = shell
        canvas.drawRoundRect(l, t, l + CASSETTE_W, t + CASSETTE_H, r, r, fill)
        val label = RectF(l + CASSETTE_W * 0.07f, t + CASSETTE_H * 0.08f, l + CASSETTE_W * 0.93f, t + CASSETTE_H * 0.64f)
        val cover = card.cover
        if (cover != null) {
            val side = minOf(cover.width, cover.height)
            val srcH = (side * label.height() / label.width()).toInt().coerceAtLeast(1)
            val src = android.graphics.Rect(
                (cover.width - side) / 2, (cover.height - srcH) / 2,
                (cover.width + side) / 2, (cover.height + srcH) / 2,
            )
            canvas.save()
            canvas.clipRect(label)
            canvas.drawBitmap(cover, src, label, labelPaint.apply { shader = null })
            canvas.restore()
        } else {
            fill.color = ColorUtils.blendARGB(vinyl, 0xFFFFFFFF.toInt(), 0.15f)
            canvas.drawRect(label, fill)
        }
        val strip = android.graphics.Path().apply {
            moveTo(l + CASSETTE_W * 0.20f, t + CASSETTE_H)
            lineTo(l + CASSETTE_W * 0.25f, t + CASSETTE_H * 0.77f)
            lineTo(l + CASSETTE_W * 0.75f, t + CASSETTE_H * 0.77f)
            lineTo(l + CASSETTE_W * 0.80f, t + CASSETTE_H)
            close()
        }
        fill.color = ColorUtils.blendARGB(shell, 0xFF000000.toInt(), 0.22f)
        canvas.drawPath(strip, fill)
        fill.color = 0x8C000000.toInt()
        for (x in floatArrayOf(0.34f, 0.5f, 0.66f)) canvas.drawCircle(l + CASSETTE_W * x, t + CASSETTE_H * 0.885f, 14f, fill)
        for ((x, y) in listOf(0.035f to 0.05f, 0.965f to 0.05f, 0.035f to 0.93f, 0.965f to 0.93f, 0.5f to 0.04f)) {
            fill.color = 0x59000000
            canvas.drawCircle(l + CASSETTE_W * x, t + CASSETTE_H * y, 10f, fill)
        }
        // The window the reels show through.
        fill.color = 0xE6141416.toInt()
        val win = RectF(l + CASSETTE_W * 0.24f, t + CASSETTE_H * 0.30f, l + CASSETTE_W * 0.76f, t + CASSETTE_H * 0.54f)
        canvas.drawRoundRect(win, win.height() / 2f, win.height() / 2f, fill)
    }

    /**
     * The reels at [ms]. The left holds more tape and turns 4 times a clip, the
     * right 6, so tape runs at one speed between them and the clip still loops
     * without a jump (a six-spoke hub looks the same every 60 degrees).
     */
    private fun drawCassetteReels(canvas: Canvas, ms: Long) {
        val l = DISC_X - CASSETTE_W / 2f
        val t = DISC_Y - CASSETTE_H / 2f
        val cy = t + CASSETTE_H * 0.42f
        val winH = CASSETTE_H * 0.24f
        val hub = winH * 0.2f
        // Both packs fit inside the window: the fuller one is just under half its height.
        val leftTape = winH * 0.46f
        val rightTape = leftTape / 1.5f
        val leftC = l + CASSETTE_W * 0.355f
        val rightC = l + CASSETTE_W * 0.645f
        val win = RectF(l + CASSETTE_W * 0.24f, t + CASSETTE_H * 0.30f, l + CASSETTE_W * 0.76f, t + CASSETTE_H * 0.54f)
        canvas.save()
        canvas.clipPath(android.graphics.Path().apply {
            addRoundRect(win, win.height() / 2f, win.height() / 2f, android.graphics.Path.Direction.CW)
        })
        fill.color = 0xFF4A2E1E.toInt()
        canvas.drawCircle(leftC, cy, leftTape, fill)
        canvas.drawCircle(rightC, cy, rightTape, fill)
        canvas.restore()
        val phase = Math.floorMod(ms, VINYL_CLIP_MS).toFloat() / VINYL_CLIP_MS
        drawHub(canvas, leftC, cy, hub, phase * 360f * 4)
        drawHub(canvas, rightC, cy, hub, phase * 360f * 6)
    }

    private fun drawHub(canvas: Canvas, x: Float, y: Float, hub: Float, angle: Float) {
        fill.color = 0xFFF2F2F2.toInt()
        canvas.drawCircle(x, y, hub, fill)
        spoke.strokeWidth = hub * 0.22f
        canvas.save()
        canvas.rotate(angle, x, y)
        for (i in 0 until 6) {
            val a = Math.toRadians(i * 60.0)
            canvas.drawLine(x, y, x + (Math.cos(a) * hub * 0.62).toFloat(), y + (Math.sin(a) * hub * 0.62).toFloat(), spoke)
        }
        canvas.restore()
        fill.color = 0xFF1C1C1E.toInt()
        canvas.drawCircle(x, y, hub * 0.3f, fill)
    }

    private val spoke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xFF1C1C1E.toInt()
    }
}

private fun drawGrooves(canvas: Canvas, groove: Paint) {
    var share = 0.24f
    while (share < 0.97f) {
        canvas.drawCircle(DISC_X, DISC_Y, DISC_R * share, groove)
        share += 0.06f
    }
}

/** The song's cover for the record, or null when it has none or it can't be loaded. */
internal suspend fun loadVinylCover(context: Context, coverUrl: String?): Bitmap? =
    withContext(Dispatchers.IO) { coverUrl?.takeIf { it.isNotBlank() }?.let { loadBitmap(context, it) } }

/** Lays out the painter off the main thread: its still parts are drawn up front. */
internal suspend fun vinylPainter(context: Context, card: VinylCard): VinylFramePainter =
    withContext(Dispatchers.Default) { VinylFramePainter(context, card) }

/**
 * The clip as an MP4 in the share folder, or null when it couldn't be made.
 * Silent on purpose: a song's recording added from outside the app is what
 * Facebook and Instagram mute or take down; the listener can add the song
 * with the story's own music sticker.
 */
@OptIn(UnstableApi::class)
internal suspend fun exportVinylVideo(context: Context, preview: VinylFramePainter): File? {
    // Its own painter: the export draws on its own thread while the screen's
    // preview keeps drawing on the main one, and a painter's paints and matrix
    // are only safe on one thread at a time.
    val painter = withContext(Dispatchers.Default) { VinylFramePainter(context, preview.card) }
    val folder = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
    val out = File(folder, VINYL_FILE_NAME)
    val backdrop = withContext(Dispatchers.IO) {
        runCatching {
            val first = Bitmap.createBitmap(VINYL_W, VINYL_H, Bitmap.Config.ARGB_8888)
            painter.draw(Canvas(first), 0L)
            File(folder, VINYL_BACKDROP_NAME).also { file ->
                file.outputStream().use { first.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }.getOrNull()
    } ?: return null
    val done = exportOverlayVideo(
        context = context,
        backdrop = backdrop,
        width = VINYL_W,
        height = VINYL_H,
        lengthMs = VINYL_CLIP_MS,
        overlay = VinylOverlay(painter),
        out = out,
    )
    return out.takeIf { done && it.length() > 0 }
}

/** Each frame of the video, drawn at its own moment into one reused bitmap. */
@OptIn(UnstableApi::class)
private class VinylOverlay(private val painter: VinylFramePainter) : BitmapOverlay() {
    private val bitmap = Bitmap.createBitmap(VINYL_W, VINYL_H, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private var drawnAt = Long.MIN_VALUE

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        // Snapped to the frame, so a frame asked for twice isn't drawn twice.
        val ms = presentationTimeUs / 1000 / FRAME_MS * FRAME_MS
        if (ms != drawnAt) {
            painter.draw(canvas, ms)
            drawnAt = ms
        }
        return bitmap
    }
}

/** How the Facebook Story button can reach Facebook on this phone. */
internal enum class FacebookRoute {
    /** Straight into a new story, with the clip as its background. */
    STORY,

    /** Facebook's own share screen, where the listener picks Story or Feed. */
    FACEBOOK_APP,

    /** Facebook isn't installed. */
    NOT_INSTALLED,
}

/**
 * Facebook's story intent only works with an App ID registered with Meta; without
 * one, or with a Facebook that doesn't take the intent, the clip goes to
 * Facebook's ordinary share screen instead.
 */
internal fun facebookRoute(appId: String, storyHandled: Boolean, facebookInstalled: Boolean): FacebookRoute = when {
    appId.isNotBlank() && storyHandled -> FacebookRoute.STORY
    facebookInstalled -> FacebookRoute.FACEBOOK_APP
    else -> FacebookRoute.NOT_INSTALLED
}

internal fun shareUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

/** Meta's "Sharing to Stories" intent, with the clip as the story's background. */
internal fun facebookStoryIntent(uri: Uri, appId: String): Intent =
    Intent(FACEBOOK_STORY_ACTION)
        .setDataAndType(uri, VIDEO_MIME)
        .putExtra(FACEBOOK_APP_ID_EXTRA, appId)
        .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

/** The clip sent to the Facebook app's own share screen. */
internal fun facebookAppIntent(uri: Uri): Intent =
    Intent(Intent.ACTION_SEND)
        .setType(VIDEO_MIME)
        .setPackage(FACEBOOK_PACKAGE)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

internal const val FACEBOOK_PACKAGE = "com.facebook.katana"
internal const val FACEBOOK_STORY_ACTION = "com.facebook.stories.ADD_TO_STORY"
private const val FACEBOOK_APP_ID_EXTRA = "com.facebook.platform.extra.APPLICATION_ID"
internal const val VIDEO_MIME = "video/mp4"

private const val VINYL_FILE_NAME = "vinyl.mp4"
private const val VINYL_BACKDROP_NAME = "vinyl-backdrop.png"
private const val FRAME_MS = 1000L / FRAME_RATE
private const val BRAND = "Spindle"

private const val DISC_X = VINYL_W / 2f
private const val DISC_Y = 880f
private const val DISC_R = 410f
private const val LABEL_R = 150f
private const val HOLE_R = 13f
private const val CENTRE_R = 62f
/** The cassette's face, 100 by 63.8 like a real one, as wide as the record. */
private const val CASSETTE_W = DISC_R * 2.2f
private const val CASSETTE_H = CASSETTE_W / (100f / 63.8f)
private const val MARGIN = 80f
private const val LOGO_W = 66f
private const val LOGO_GAP = 20f
private const val FOOT_BASELINE = 1800f
