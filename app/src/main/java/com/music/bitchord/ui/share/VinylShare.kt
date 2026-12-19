package com.music.bitchord.ui.share

import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.CdDeck
import com.music.bitchord.ui.player.ReelDeck
import com.music.bitchord.ui.player.drawCdDeck
import com.music.bitchord.ui.player.drawOpenReelDeck
import com.music.bitchord.ui.player.OpenReelDeck
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
import com.music.bitchord.ui.player.ShareClip
import com.music.bitchord.ui.player.exportOverlayVideo
import com.music.bitchord.ui.replay.Fonts
import com.music.bitchord.ui.replay.drawLogo
import com.music.bitchord.ui.replay.ellipsised
import com.music.bitchord.ui.replay.loadBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The clip's size, timing and layout are shared with the computer app (see [ShareClip]).
internal const val VINYL_W = ShareClip.WIDTH
internal const val VINYL_H = ShareClip.HEIGHT
internal const val VINYL_TURN_MS = ShareClip.TURN_MS
internal const val VINYL_CLIP_MS = ShareClip.CLIP_MS

/** How far round the record is at [ms], in degrees, 0 until just under 360. */
internal fun vinylAngleAt(ms: Long): Float = ShareClip.recordAngleAt(ms)

/** What the clip shows: the song, its cover and the words drawn on it. */
internal class VinylCard(
    val title: String,
    val artist: String,
    /** The line above the record, already in the listener's language. */
    val eyebrow: String,
    val cover: Bitmap?,
    /** The record's colour, as ARGB: the background's tint and the record's centre. */
    val colour: Int,
    /** What turns in the record's place: the record itself, a cassette or a reel-to-reel deck. */
    val medium: VinylMedium = VinylMedium.RECORD,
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
    private val tape = TapeDeckPainter()
    /** The CD is drawn with the player's own Compose drawing, through this scope onto the frame. */
    private val cdScope = CanvasDrawScope()
    private val cdCover = card.cover?.asImageBitmap()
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
        if (card.medium != VinylMedium.RECORD) {
            drawTape(canvas, ms)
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
        val eyebrow = type.label(ShareClip.EYEBROW_SIZE, 0xB3FFFFFF.toInt(), tracking = 0.22f).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(card.eyebrow, VINYL_W / 2f, ShareClip.EYEBROW_BASELINE, eyebrow)

        // Without a cover the record is plain coloured vinyl, which never turns visibly
        // except at its label, so it can be drawn once here.
        if (card.medium == VinylMedium.CASSETTE) {
            tape.drawCassetteStill(
                canvas, DISC_X - CASSETTE_W / 2f, DISC_Y - CASSETTE_H / 2f, CASSETTE_W,
                shell = ColorUtils.blendARGB(vinyl, 0xFF000000.toInt(), 0.35f),
                cover = card.cover,
                fallback = ColorUtils.blendARGB(vinyl, 0xFFFFFFFF.toInt(), 0.15f),
            )
        } else if (card.medium == VinylMedium.REEL || card.medium == VinylMedium.CD || card.medium == VinylMedium.OPEN_REEL) {
            // The whole deck turns or moves, so it is drawn each frame.
        } else if (card.cover == null) {
            fill.color = vinyl
            canvas.drawCircle(DISC_X, DISC_Y, DISC_R, fill)
            drawGrooves(canvas, groove)
        }

        val width = VINYL_W - MARGIN * 2
        val title = type.heading(ShareClip.TITLE_SIZE, 0xFFFFFFFF.toInt()).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(ellipsised(card.title, title, width), VINYL_W / 2f, ShareClip.TITLE_BASELINE, title)
        val artist = type.body(ShareClip.ARTIST_SIZE, 0xB3FFFFFF.toInt()).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(ellipsised(card.artist, artist, width), VINYL_W / 2f, ShareClip.ARTIST_BASELINE, artist)

        // The Spindle mark and its name, centred together at the foot.
        val name = type.label(ShareClip.BRAND_SIZE, 0xE6FFFFFF.toInt(), tracking = 0.02f)
        val total = LOGO_W + LOGO_GAP + name.measureText(BRAND)
        val left = (VINYL_W - total) / 2f
        drawLogo(canvas, context, right = left + LOGO_W, baseline = FOOT_BASELINE)
        canvas.drawText(BRAND, left + LOGO_W + LOGO_GAP, FOOT_BASELINE, name)
    }

    /**
     * The reels at [ms]. The left holds more tape and turns 4 times a clip, the
     * right 6, so tape runs at one speed between them and the clip still loops
     * without a jump (whole turns, so even the cover on a reel comes back round).
     */
    private fun drawTape(canvas: Canvas, ms: Long) {
        val phase = ShareClip.tapePhase(ms)
        when (card.medium) {
            VinylMedium.CASSETTE -> tape.drawCassetteReels(
                canvas, DISC_X - CASSETTE_W / 2f, DISC_Y - CASSETTE_H / 2f, CASSETTE_W,
                leftPack = CASSETTE_LEFT_PACK, rightPack = CASSETTE_LEFT_PACK / 1.5f,
                leftAngle = phase * 360f * 4, rightAngle = phase * 360f * 6, progress = 0.3f,
            )
            VinylMedium.REEL -> tape.drawReelDeck(
                canvas, DISC_X - REEL_DECK_W / 2f, DISC_Y - REEL_DECK_W * ReelDeck.HEIGHT / 2f, REEL_DECK_W,
                ColorUtils.blendARGB(vinyl, 0xFF000000.toInt(), 0.35f), card.cover,
                leftPack = REEL_LEFT_PACK, rightPack = REEL_LEFT_PACK / 1.5f,
                leftAngle = phase * 360f * 4, rightAngle = phase * 360f * 6,
            )
            VinylMedium.CD -> drawCd(canvas, ms)
            VinylMedium.OPEN_REEL -> drawOpenReel(canvas, ms)
            VinylMedium.RECORD -> Unit
        }
    }

    /** Open Reel at [ms]: the lower reel turns [ShareClip.OPEN_REEL_LOWER_TURNS] whole times a clip and the upper one [ShareClip.OPEN_REEL_UPPER_TURNS], so it loops. */
    private fun drawOpenReel(canvas: Canvas, ms: Long) {
        val u = ShareClip.OPEN_REEL_UNIT
        val phase = ShareClip.tapePhase(ms)
        canvas.save()
        canvas.translate(DISC_X - u / 2f, DISC_Y - u * OpenReelDeck.HEIGHT / 2f)
        cdScope.draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(u, u * OpenReelDeck.HEIGHT)) {
            drawOpenReelDeck(
                cdCover, u,
                upperAngle = phase * 360f * ShareClip.OPEN_REEL_UPPER_TURNS,
                lowerAngle = phase * 360f * ShareClip.OPEN_REEL_LOWER_TURNS,
                progress = 0.3f, running = true,
                tint = androidx.compose.ui.graphics.Color(ColorUtils.blendARGB(vinyl, 0xFF000000.toInt(), 0.35f)),
            )
        }
        canvas.restore()
    }

    /** The CD player at [ms]: the disc turns [ShareClip.CD_TURNS] whole times a clip, so it loops. */
    private fun drawCd(canvas: Canvas, ms: Long) {
        val w = ShareClip.CD_DECK_W
        val h = w * CdDeck.HEIGHT
        canvas.save()
        canvas.translate(DISC_X - w / 2f, DISC_Y - h / 2f)
        cdScope.draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(w, h)) {
            drawCdDeck(
                cdCover, ShareClip.cdAngleAt(ms), progress = 0.3f, running = true,
                tint = androidx.compose.ui.graphics.Color(ColorUtils.blendARGB(vinyl, 0xFF000000.toInt(), 0.35f)),
            )
        }
        canvas.restore()
    }
}

private fun drawGrooves(canvas: Canvas, groove: Paint) {
    for (share in ShareClip.grooveShares) canvas.drawCircle(DISC_X, DISC_Y, DISC_R * share, groove)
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
private const val BRAND = ShareClip.BRAND

private const val DISC_X = ShareClip.DISC_X
private const val DISC_Y = ShareClip.DISC_Y
private const val DISC_R = ShareClip.DISC_R
private const val LABEL_R = ShareClip.LABEL_R
private const val HOLE_R = ShareClip.HOLE_R
private const val CENTRE_R = ShareClip.CENTRE_R
private const val CASSETTE_W = ShareClip.CASSETTE_W
private const val CASSETTE_H = ShareClip.CASSETTE_H
private const val CASSETTE_LEFT_PACK = ShareClip.CASSETTE_LEFT_PACK
private const val REEL_DECK_W = ShareClip.REEL_DECK_W
private const val REEL_LEFT_PACK = ShareClip.REEL_LEFT_PACK
private const val MARGIN = ShareClip.MARGIN
private const val LOGO_W = ShareClip.LOGO_W
private const val LOGO_GAP = ShareClip.LOGO_GAP
private const val FOOT_BASELINE = ShareClip.FOOT_BASELINE
