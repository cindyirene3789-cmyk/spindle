package com.cindy.spindle.desktop.share

import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.ShareClip
import com.music.bitchord.ui.player.ShareClip.CASSETTE_H
import com.music.bitchord.ui.player.ShareClip.CASSETTE_LEFT_PACK
import com.music.bitchord.ui.player.ShareClip.CASSETTE_W
import com.music.bitchord.ui.player.ShareClip.CENTRE_R
import com.music.bitchord.ui.player.ShareClip.DISC_R
import com.music.bitchord.ui.player.ShareClip.DISC_X
import com.music.bitchord.ui.player.ShareClip.DISC_Y
import com.music.bitchord.ui.player.ShareClip.HEIGHT
import com.music.bitchord.ui.player.ShareClip.HOLE_R
import com.music.bitchord.ui.player.ShareClip.LABEL_R
import com.music.bitchord.ui.player.ShareClip.REEL_DECK_W
import com.music.bitchord.ui.player.ShareClip.REEL_LEFT_PACK
import com.music.bitchord.ui.player.ShareClip.WIDTH
import com.music.bitchord.ui.player.CdDeck
import com.music.bitchord.ui.player.ReelDeck
import com.music.bitchord.ui.player.drawCdDeck
import com.music.bitchord.ui.player.drawOpenReelDeck
import com.music.bitchord.ui.player.OpenReelDeck
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontSlant
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Path
import org.jetbrains.skia.Picture
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.TextLine
import org.jetbrains.skia.Typeface

/** What the clip shows: the song, its cover and the words drawn on it. */
class ShareCard(
    val title: String,
    val artist: String,
    /** The line above the record, such as NOW SPINNING. */
    val eyebrow: String,
    val cover: Image?,
    /** The record's colour, as ARGB: the background's tint and the record's centre. */
    val colour: Int,
    val medium: VinylMedium = VinylMedium.RECORD,
)

/**
 * Draws the clip's frames at 1080×1920, for the window's preview and for every
 * frame of the video, so what is shown is what is saved. The computer app's
 * twin of the phone's painter: the same layout and timing ([ShareClip]) and
 * the same measurements for the tape decks, drawn with Skia. Everything that
 * doesn't move is recorded once; each frame replays it and draws the turning
 * parts over it. One painter per drawing thread.
 */
class ShareClipPainter(val card: ShareCard) {
    private val vinyl = card.colour
    private val tape = TapeDeckSkia()
    /** The CD is drawn with the player's own Compose drawing, through this scope onto the frame. */
    private val cdScope = CanvasDrawScope()
    private val cdCover = card.cover?.toComposeImageBitmap()
    private val fill = Paint().apply { isAntiAlias = true }
    private val sheen = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.STROKE
        strokeWidth = 7f
        strokeCap = PaintStrokeCap.ROUND
        color = 0x59FFFFFF
    }
    private val groove = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.STROKE
        strokeWidth = 3f
        color = 0x29000000
    }
    private val rim = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.STROKE
        strokeWidth = 6f
        color = 0x66000000
    }
    private val arcBox = Rect.makeLTRB(DISC_X - DISC_R * 0.8f, DISC_Y - DISC_R * 0.8f, DISC_X + DISC_R * 0.8f, DISC_Y + DISC_R * 0.8f)
    private val base: Picture = PictureRecorder().run {
        drawBase(beginRecording(Rect.makeWH(WIDTH.toFloat(), HEIGHT.toFloat())))
        finishRecordingAsPicture()
    }

    /** The frame at [ms] into the clip, on [canvas] at 1080×1920. */
    fun draw(canvas: Canvas, ms: Long) {
        canvas.drawPicture(base)
        val phase = ShareClip.tapePhase(ms)
        when (card.medium) {
            VinylMedium.CASSETTE -> tape.drawCassetteReels(
                canvas, DISC_X - CASSETTE_W / 2f, DISC_Y - CASSETTE_H / 2f, CASSETTE_W,
                leftPack = CASSETTE_LEFT_PACK, rightPack = CASSETTE_LEFT_PACK / 1.5f,
                leftAngle = phase * 360f * 4, rightAngle = phase * 360f * 6, progress = 0.3f,
            )
            VinylMedium.REEL -> tape.drawReelDeck(
                canvas, DISC_X - REEL_DECK_W / 2f, DISC_Y - REEL_DECK_W * ReelDeck.HEIGHT / 2f, REEL_DECK_W,
                mix(vinyl, BLACK, 0.35f), card.cover,
                leftPack = REEL_LEFT_PACK, rightPack = REEL_LEFT_PACK / 1.5f,
                leftAngle = phase * 360f * 4, rightAngle = phase * 360f * 6,
            )
            VinylMedium.CD -> drawCd(canvas, ms)
            VinylMedium.OPEN_REEL -> drawOpenReel(canvas, ms)
            VinylMedium.RECORD -> drawRecord(canvas, ms)
        }
    }

    /** Open Reel at [ms]: the lower reel turns [ShareClip.OPEN_REEL_LOWER_TURNS] whole times a clip and the upper one [ShareClip.OPEN_REEL_UPPER_TURNS], so it loops. */
    private fun drawOpenReel(canvas: Canvas, ms: Long) {
        val u = ShareClip.OPEN_REEL_UNIT
        val phase = ShareClip.tapePhase(ms)
        canvas.save()
        canvas.translate(DISC_X - u / 2f, DISC_Y - u * OpenReelDeck.HEIGHT / 2f)
        cdScope.draw(Density(1f), LayoutDirection.Ltr, canvas.asComposeCanvas(), Size(u, u * OpenReelDeck.HEIGHT)) {
            drawOpenReelDeck(
                cdCover, u,
                upperAngle = phase * 360f * ShareClip.OPEN_REEL_UPPER_TURNS,
                lowerAngle = phase * 360f * ShareClip.OPEN_REEL_LOWER_TURNS,
                progress = 0.3f, running = true,
                tint = androidx.compose.ui.graphics.Color(mix(vinyl, BLACK, 0.35f)),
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
        cdScope.draw(Density(1f), LayoutDirection.Ltr, canvas.asComposeCanvas(), Size(w, h)) {
            drawCdDeck(cdCover, ShareClip.cdAngleAt(ms), progress = 0.3f, running = true, tint = androidx.compose.ui.graphics.Color(mix(vinyl, BLACK, 0.35f)))
        }
        canvas.restore()
    }

    private fun drawRecord(canvas: Canvas, ms: Long) {
        val cover = card.cover
        if (cover != null) {
            // The cover cropped to a square, filling the whole disc, turned with it.
            val scale = DISC_R * 2f / minOf(cover.width, cover.height)
            val local = Matrix33.makeTranslate(DISC_X, DISC_Y)
                .makeConcat(Matrix33.makeRotate(ShareClip.recordAngleAt(ms)))
                .makeConcat(Matrix33.makeScale(scale, scale))
                .makeConcat(Matrix33.makeTranslate(-cover.width / 2f, -cover.height / 2f))
            fill.shader = cover.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, local)
            canvas.drawCircle(DISC_X, DISC_Y, DISC_R, fill)
            fill.shader = null
            drawGrooves(canvas)
            canvas.drawCircle(DISC_X, DISC_Y, DISC_R - rim.strokeWidth / 2f, rim)
            // A small centre in the record's own colour, round the spindle hole.
            fill.color = vinyl
            canvas.drawCircle(DISC_X, DISC_Y, CENTRE_R, fill)
        } else {
            fill.color = mix(vinyl, BLACK, 0.55f)
            canvas.drawCircle(DISC_X, DISC_Y, LABEL_R, fill)
        }
        fill.color = 0xFF0B0B0B.toInt()
        canvas.drawCircle(DISC_X, DISC_Y, HOLE_R, fill)
        // Light catching the grooves. It stays put while the record turns under it.
        canvas.drawArc(arcBox.left, arcBox.top, arcBox.right, arcBox.bottom, 200f, 34f, false, sheen)
        canvas.drawArc(arcBox.left, arcBox.top, arcBox.right, arcBox.bottom, 20f, 34f, false, sheen)
    }

    private fun drawGrooves(canvas: Canvas) {
        for (share in ShareClip.grooveShares) canvas.drawCircle(DISC_X, DISC_Y, DISC_R * share, groove)
    }

    private fun drawBase(canvas: Canvas) {
        val top = mix(vinyl, BLACK, 0.62f)
        fill.shader = linear(0f, 0f, 0f, HEIGHT.toFloat(), intArrayOf(top, 0xFF0B0B0B.toInt()))
        canvas.drawRect(Rect.makeWH(WIDTH.toFloat(), HEIGHT.toFloat()), fill)
        fill.shader = null
        drawCentred(canvas, card.eyebrow, ShareClip.EYEBROW_BASELINE, Fonts.label(ShareClip.EYEBROW_SIZE), 0xB3FFFFFF.toInt(), tracking = 0.22f)
        when {
            card.medium == VinylMedium.CASSETTE -> tape.drawCassetteStill(
                canvas, DISC_X - CASSETTE_W / 2f, DISC_Y - CASSETTE_H / 2f, CASSETTE_W,
                shell = mix(vinyl, BLACK, 0.35f),
                cover = card.cover,
                fallback = mix(vinyl, WHITE, 0.15f),
            )
            // The whole deck turns or moves, so it is drawn each frame.
            card.medium == VinylMedium.REEL || card.medium == VinylMedium.CD || card.medium == VinylMedium.OPEN_REEL -> Unit
            // Plain coloured vinyl never turns visibly except at its label, so it is drawn once here.
            card.cover == null -> {
                fill.color = vinyl
                canvas.drawCircle(DISC_X, DISC_Y, DISC_R, fill)
                drawGrooves(canvas)
            }
        }
        val width = WIDTH - ShareClip.MARGIN * 2
        drawCentred(canvas, card.title, ShareClip.TITLE_BASELINE, Fonts.heading(ShareClip.TITLE_SIZE), WHITE, maxWidth = width)
        drawCentred(canvas, card.artist, ShareClip.ARTIST_BASELINE, Fonts.body(ShareClip.ARTIST_SIZE), 0xB3FFFFFF.toInt(), maxWidth = width)
        // The Spindle mark and its name, centred together at the foot.
        val brandFont = Fonts.label(ShareClip.BRAND_SIZE)
        val brand = trackedWidth(ShareClip.BRAND, brandFont, 0.02f)
        val left = (WIDTH - (ShareClip.LOGO_W + ShareClip.LOGO_GAP + brand)) / 2f
        SpindleMark.draw(canvas, left, ShareClip.FOOT_BASELINE - ShareClip.LOGO_W, ShareClip.LOGO_W, 0xE6FFFFFF.toInt())
        drawTracked(canvas, ShareClip.BRAND, left + ShareClip.LOGO_W + ShareClip.LOGO_GAP, ShareClip.FOOT_BASELINE, brandFont, 0xE6FFFFFF.toInt(), 0.02f)
    }

    /** [text] centred on the frame at [baseline], trimmed with an ellipsis to [maxWidth]. */
    private fun drawCentred(canvas: Canvas, text: String, baseline: Float, font: Font, colour: Int, tracking: Float = 0f, maxWidth: Float = Float.MAX_VALUE) {
        var shown = text
        if (trackedWidth(shown, font, tracking) > maxWidth) {
            var end = text.length
            while (end > 1 && trackedWidth(text.take(end) + "…", font, tracking) > maxWidth) end--
            shown = text.take(end).trimEnd() + "…"
        }
        drawTracked(canvas, shown, (WIDTH - trackedWidth(shown, font, tracking)) / 2f, baseline, font, colour, tracking)
    }

    /** Letter spacing as Android has it: [tracking] ems added after each character. */
    private fun drawTracked(canvas: Canvas, text: String, x: Float, baseline: Float, font: Font, colour: Int, tracking: Float) {
        fill.color = colour
        if (tracking == 0f) {
            canvas.drawTextLine(TextLine.make(text, font), x, baseline, fill)
            return
        }
        var at = x
        for (ch in text) {
            val glyph = TextLine.make(ch.toString(), font)
            canvas.drawTextLine(glyph, at, baseline, fill)
            at += glyph.width + font.size * tracking
        }
    }

    private fun trackedWidth(text: String, font: Font, tracking: Float): Float =
        if (tracking == 0f) TextLine.make(text, font).width
        else text.sumOf { TextLine.make(it.toString(), font).width.toDouble() }.toFloat() + font.size * tracking * text.length
}

/**
 * The clip's type: the computer's own system face (San Francisco on a Mac,
 * Segoe UI on Windows), in the weights the phone's clip uses.
 */
private object Fonts {
    private val families = arrayOf("SF Pro Display", ".AppleSystemUIFont", "Helvetica Neue", "Segoe UI", "Arial")
    private val heavy by lazy { face(FontStyle(900, 5, FontSlant.UPRIGHT)) }
    private val semibold by lazy { face(FontStyle(600, 5, FontSlant.UPRIGHT)) }
    private val regular by lazy { face(FontStyle.NORMAL) }

    fun heading(size: Float) = Font(heavy, size)
    fun body(size: Float) = Font(regular, size)
    fun label(size: Float) = Font(semibold, size)

    private fun face(style: FontStyle): Typeface? =
        families.firstNotNullOfOrNull { FontMgr.default.matchFamilyStyle(it, style) }
            ?: FontMgr.default.matchFamilyStyle(null, style)
}

/** The Spindle mark (the app's logo vector), drawn in one colour. */
internal object SpindleMark {
    private const val VIEWPORT = 256f
    private const val GROUP_SCALE = 0.92f
    private val ring = Path.makeFromSVGString("M52,140 A68,68 0 1,0 188,140 A68,68 0 1,0 52,140 Z")
    private val label = Path.makeFromSVGString("M96,140 A24,24 0 1,0 144,140 A24,24 0 1,0 96,140 Z M114,140 A6,6 0 1,0 126,140 A6,6 0 1,0 114,140 Z")
        .apply { fillMode = org.jetbrains.skia.PathFillMode.EVEN_ODD }
    private val arm = Path.makeFromSVGString("M204,58 L204,118 L170,152")
    private val pivot = Path.makeFromSVGString("M191,58 A13,13 0 1,0 217,58 A13,13 0 1,0 191,58 Z")

    fun draw(canvas: Canvas, left: Float, top: Float, size: Float, colour: Int) {
        val stroke = Paint().apply {
            isAntiAlias = true
            mode = PaintMode.STROKE
            strokeWidth = 12f
            strokeCap = PaintStrokeCap.ROUND
            strokeJoin = org.jetbrains.skia.PaintStrokeJoin.ROUND
            color = colour
        }
        val solid = Paint().apply { isAntiAlias = true; color = colour }
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(size / VIEWPORT, size / VIEWPORT)
        // The vector's group: scaled about its centre.
        canvas.translate(VIEWPORT / 2f, VIEWPORT / 2f)
        canvas.scale(GROUP_SCALE, GROUP_SCALE)
        canvas.translate(-VIEWPORT / 2f, -VIEWPORT / 2f)
        canvas.drawPath(ring, stroke)
        canvas.drawPath(label, solid)
        canvas.drawPath(arm, stroke)
        canvas.drawPath(pivot, solid)
        canvas.restore()
    }
}


internal const val WHITE = 0xFFFFFFFF.toInt()
internal const val BLACK = 0xFF000000.toInt()

/** [a] moved [amount] of the way to [b], channel by channel, alpha included (Android's ColorUtils.blendARGB). */
internal fun mix(a: Int, b: Int, amount: Float): Int {
    val inverse = 1f - amount
    fun channel(shift: Int) = ((((a ushr shift) and 0xFF) * inverse + ((b ushr shift) and 0xFF) * amount).toInt() and 0xFF) shl shift
    return channel(24) or channel(16) or channel(8) or channel(0)
}

/** [colour] with its alpha replaced by [alpha] (0 to 255). */
internal fun withAlpha(colour: Int, alpha: Int): Int = (colour and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
