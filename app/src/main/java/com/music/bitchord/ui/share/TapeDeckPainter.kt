package com.music.bitchord.ui.share

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.music.bitchord.ui.player.CassetteFace
import com.music.bitchord.ui.player.ReelDeck
import kotlin.math.cos
import kotlin.math.sin

/**
 * The cassette and the reel-to-reel deck for the share clip and the widget,
 * drawn from the same measurements as the player's ([CassetteFace], [ReelDeck])
 * so all three look alike. Not thread-safe: one painter per drawing thread.
 */
internal class TapeDeckPainter {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val labelMatrix = Matrix()
    private val box = RectF()
    private val path = Path()
    private var shaderCover: Bitmap? = null
    private var coverShader: BitmapShader? = null

    /** One shader per cover, kept across frames: the share clip draws the deck every frame. */
    private fun shaderFor(cover: Bitmap): BitmapShader =
        coverShader?.takeIf { shaderCover === cover }
            ?: BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                coverShader = it
                shaderCover = cover
            }

    /**
     * Everything on the cassette that stays still, [w] wide with its top left at
     * ([l], [t]): the shell, the screws, the cover as its label ([fallback] when
     * there is none), the strip at the foot and the empty window.
     */
    fun drawCassetteStill(canvas: Canvas, l: Float, t: Float, w: Float, shell: Int, cover: Bitmap?, fallback: Int) {
        val h = w / CassetteFace.ASPECT
        val bodyH = h * 0.985f
        val r = w * CassetteFace.CORNER
        fill.shader = null
        fill.color = 0x73000000
        canvas.drawRoundRect(l, t + h * 0.015f, l + w, t + h, r, r, fill)
        fill.shader = LinearGradient(
            0f, t, 0f, t + bodyH,
            intArrayOf(mix(shell, WHITE, 0.12f), shell, mix(shell, BLACK, 0.30f)), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(l, t, l + w, t + bodyH, r, r, fill)
        fill.shader = null
        line.strokeWidth = w * CassetteFace.RIM
        line.shader = LinearGradient(
            0f, t, 0f, t + bodyH,
            intArrayOf(0x99FFFFFF.toInt(), 0x24FFFFFF, 0x61FFFFFF), null, Shader.TileMode.CLAMP,
        )
        val rim = line.strokeWidth / 2f
        canvas.drawRoundRect(l + rim, t + rim, l + w - rim, t + bodyH - rim, r - rim, r - rim, line)
        line.shader = null
        val inset = w * CassetteFace.FRAME_INSET
        val frameR = r * 0.6f
        stroke(canvas, 0x66000000, w * 0.004f) { drawRoundRect(l + inset, t + inset, l + w - inset, t + bodyH - inset, frameR, frameR, it) }
        val i2 = inset + w * 0.004f
        stroke(canvas, 0x1AFFFFFF, w * 0.003f) { drawRoundRect(l + i2, t + i2, l + w - i2, t + bodyH - i2, frameR, frameR, it) }

        box.set(l + w * CassetteFace.LABEL_LEFT, t + h * CassetteFace.LABEL_TOP, l + w * CassetteFace.LABEL_RIGHT, t + h * CassetteFace.LABEL_BOTTOM)
        val labelR = w * CassetteFace.LABEL_CORNER
        if (cover != null) {
            // The cover cropped to the label's shape, filling it.
            val scale = maxOf(box.width() / cover.width, box.height() / cover.height)
            labelMatrix.reset()
            labelMatrix.postTranslate(-cover.width / 2f, -cover.height / 2f)
            labelMatrix.postScale(scale, scale)
            labelMatrix.postTranslate(box.centerX(), box.centerY())
            picture.shader = shaderFor(cover).apply { setLocalMatrix(labelMatrix) }
            canvas.drawRoundRect(box, labelR, labelR, picture)
            picture.shader = null
        } else {
            fill.color = fallback
            canvas.drawRoundRect(box, labelR, labelR, fill)
        }
        stroke(canvas, 0x73000000, w * 0.004f) { drawRoundRect(box, labelR, labelR, it) }

        path.reset()
        path.moveTo(l + w * CassetteFace.STRIP_BOTTOM_LEFT, t + bodyH)
        path.lineTo(l + w * CassetteFace.STRIP_TOP_LEFT, t + h * CassetteFace.STRIP_TOP)
        path.lineTo(l + w * CassetteFace.STRIP_TOP_RIGHT, t + h * CassetteFace.STRIP_TOP)
        path.lineTo(l + w * CassetteFace.STRIP_BOTTOM_RIGHT, t + bodyH)
        path.close()
        fill.color = mix(shell, BLACK, 0.32f)
        canvas.drawPath(path, fill)
        stroke(canvas, 0x29FFFFFF, w * 0.003f) { drawPath(path, it) }
        val holesY = t + h * CassetteFace.HOLES_Y
        for (x in CassetteFace.ROUND_HOLES_X) {
            fill.color = 0xFF0B0B0C.toInt()
            canvas.drawCircle(l + w * x, holesY, w * CassetteFace.ROUND_HOLE_R, fill)
            stroke(canvas, 0x33FFFFFF, w * 0.003f) { drawCircle(l + w * x, holesY, w * CassetteFace.ROUND_HOLE_R, it) }
        }
        val side = w * CassetteFace.SQUARE_HOLE
        for (x in CassetteFace.SQUARE_HOLES_X) {
            box.set(l + w * x - side / 2f, holesY - side / 2f, l + w * x + side / 2f, holesY + side / 2f)
            fill.color = 0xFF0B0B0C.toInt()
            canvas.drawRoundRect(box, side * 0.2f, side * 0.2f, fill)
            stroke(canvas, 0x33FFFFFF, w * 0.003f) { drawRoundRect(box, side * 0.2f, side * 0.2f, it) }
        }
        drawScrew(canvas, l + w * 0.5f, t + h * CassetteFace.BOTTOM_SCREW_Y, w * CassetteFace.BOTTOM_SCREW_R)
        val screws = CassetteFace.SCREWS
        for (i in screws.indices step 2) drawScrew(canvas, l + w * screws[i], t + h * screws[i + 1], w * CassetteFace.SCREW_R)

        windowBox(l, t, w)
        fill.color = 0xF20E0E10.toInt()
        canvas.drawRoundRect(box, box.height() / 2f, box.height() / 2f, fill)
    }

    /**
     * The cassette's turning parts over [drawCassetteStill]: the tape packs
     * ([leftPack] and [rightPack], as shares of the window's height), the strand,
     * the hubs at their angles, the glare and the track's dot at [progress].
     */
    fun drawCassetteReels(
        canvas: Canvas, l: Float, t: Float, w: Float,
        leftPack: Float, rightPack: Float, leftAngle: Float, rightAngle: Float, progress: Float,
    ) {
        val h = w / CassetteFace.ASPECT
        windowBox(l, t, w)
        val winH = box.height()
        val cy = box.centerY()
        val leftX = l + w * CassetteFace.LEFT_REEL_X
        val rightX = l + w * CassetteFace.RIGHT_REEL_X
        canvas.save()
        path.reset()
        path.addRoundRect(box, winH / 2f, winH / 2f, Path.Direction.CW)
        canvas.clipPath(path)
        for ((x, share) in listOf(leftX to leftPack, rightX to rightPack)) {
            val r = winH * share
            fill.shader = RadialGradient(x, cy, r.coerceAtLeast(1f), 0xFF6E4A33.toInt(), 0xFF3A2416.toInt(), Shader.TileMode.CLAMP)
            canvas.drawCircle(x, cy, r, fill)
            fill.shader = null
            stroke(canvas, 0x4DFFFFFF, winH * 0.025f) { drawCircle(x, cy, winH * CassetteFace.FULL_PACK, it) }
        }
        line.color = 0xFF5A3A26.toInt()
        line.strokeWidth = winH * 0.03f
        canvas.drawLine(leftX, cy + winH * leftPack, rightX, cy + winH * rightPack, line)
        canvas.restore()
        stroke(canvas, 0x42FFFFFF, w * 0.004f) { drawRoundRect(box, winH / 2f, winH / 2f, it) }
        val hub = winH * CassetteFace.HUB
        drawCassetteHub(canvas, leftX, cy, hub, leftAngle)
        drawCassetteHub(canvas, rightX, cy, hub, rightAngle)
        line.color = 0x1FFFFFFF
        line.strokeWidth = winH * 0.05f
        canvas.drawLine(box.left + box.width() * 0.08f, box.top + winH * 0.22f, box.left + box.width() * 0.30f, box.top + winH * 0.22f, line)

        val y = t + h * CassetteFace.TRACK_Y
        val x0 = l + w * CassetteFace.TRACK_LEFT
        val x1 = l + w * CassetteFace.TRACK_RIGHT
        line.color = 0x38FFFFFF
        line.strokeWidth = w * 0.0035f
        canvas.drawLine(x0, y, x1, y, line)
        line.color = 0x2EFFFFFF
        line.strokeWidth = w * 0.002f
        val tick = h * 0.012f
        for (i in 0..CassetteFace.TRACK_TICKS) {
            val x = x0 + (x1 - x0) * i / CassetteFace.TRACK_TICKS
            canvas.drawLine(x, y - tick, x, y + tick, line)
        }
        val dot = x0 + (x1 - x0) * progress
        fill.color = 0x38FFFFFF
        canvas.drawCircle(dot, y, w * CassetteFace.TRACK_DOT_R * 2f, fill)
        fill.color = WHITE
        canvas.drawCircle(dot, y, w * CassetteFace.TRACK_DOT_R, fill)
    }

    /**
     * The whole reel-to-reel deck, [w] wide with its top left at ([l], [t]):
     * reels holding [leftPack] and [rightPack] (shares of a reel's radius) turned
     * to their angles with [cover] at their centres, the plate, head, rollers and
     * tape. [tint] colours the clear plastic.
     */
    fun drawReelDeck(
        canvas: Canvas, l: Float, t: Float, w: Float, tint: Int, cover: Bitmap?,
        leftPack: Float, rightPack: Float, leftAngle: Float, rightAngle: Float,
    ) {
        val plastic = mix(tint, WHITE, 0.45f)
        drawReel(canvas, l + w * ReelDeck.LEFT_X, t + w * ReelDeck.REELS_Y, w, leftPack, leftAngle, plastic, cover)
        drawReel(canvas, l + w * ReelDeck.RIGHT_X, t + w * ReelDeck.REELS_Y, w, rightPack, rightAngle, plastic, cover)

        box.set(l + w * ReelDeck.PLATE_LEFT, t + w * ReelDeck.PLATE_TOP, l + w * ReelDeck.PLATE_RIGHT, t + w * ReelDeck.PLATE_BOTTOM)
        val corner = w * ReelDeck.PLATE_CORNER
        fill.color = 0x73000000
        canvas.drawRoundRect(box.left, box.top + w * 0.006f, box.right, box.bottom + w * 0.006f, corner, corner, fill)
        fill.shader = LinearGradient(
            0f, box.top, 0f, box.bottom,
            intArrayOf(0xFF3C3D42.toInt(), 0xFF26272B.toInt(), 0xFF1B1C1F.toInt()), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(box, corner, corner, fill)
        fill.shader = null
        line.shader = LinearGradient(0f, box.top, 0f, box.bottom, 0x8CFFFFFF.toInt(), 0x1FFFFFFF, Shader.TileMode.CLAMP)
        line.strokeWidth = w * 0.004f
        canvas.drawRoundRect(box, corner, corner, line)
        line.shader = null
        val bevel = w * 0.008f
        stroke(canvas, 0x59000000, w * 0.002f) {
            drawRoundRect(box.left + bevel, box.top + bevel, box.right - bevel, box.bottom - bevel, corner * 0.6f, corner * 0.6f, it)
        }
        val screws = ReelDeck.PLATE_SCREWS
        for (i in screws.indices step 2) drawScrew(canvas, l + w * screws[i], t + w * screws[i + 1], w * ReelDeck.PLATE_SCREW_R)

        val hx = l + w * ReelDeck.HEAD_X
        val hy = t + w * ReelDeck.HEAD_Y
        val hw = w * ReelDeck.HEAD_W
        val hh = w * ReelDeck.HEAD_H
        fill.color = 0xFF151518.toInt()
        canvas.drawRoundRect(hx - hw * 0.62f, hy - hh * 0.58f, hx + hw * 0.62f, hy + hh * 0.58f, hw * 0.14f, hw * 0.14f, fill)
        fill.shader = LinearGradient(
            0f, hy - hh / 2f, 0f, hy + hh / 2f,
            intArrayOf(0xFFF0F0F3.toInt(), 0xFFA8A8AE.toInt(), 0xFF7C7C82.toInt()), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(hx - hw / 2f, hy - hh / 2f, hx + hw / 2f, hy + hh / 2f, hw * 0.12f, hw * 0.12f, fill)
        fill.shader = null
        stroke(canvas, 0x47000000, w * 0.002f) {
            drawRoundRect(hx - hw * 0.30f, hy - hh * 0.22f, hx + hw * 0.30f, hy + hh * 0.22f, hw * 0.06f, hw * 0.06f, it)
        }

        val points = ReelDeck.tapePath(leftPack, rightPack)
        path.reset()
        path.moveTo(l + w * points[0], t + w * points[1])
        for (i in 2 until points.size step 2) path.lineTo(l + w * points[i], t + w * points[i + 1])
        stroke(canvas, 0xFF8A5A3A.toInt(), w * 0.006f) { drawPath(path, it) }
        stroke(canvas, 0x2EFFFFFF, w * 0.0015f) { drawPath(path, it) }

        val rollers = ReelDeck.ROLLERS
        val rr = w * ReelDeck.ROLLER_R
        for (i in rollers.indices step 2) {
            val x = l + w * rollers[i]
            val y = t + w * rollers[i + 1]
            fill.color = 0xFF0E0E10.toInt()
            canvas.drawCircle(x, y, rr * 1.3f, fill)
            fill.shader = RadialGradient(x - rr * 0.3f, y - rr * 0.3f, rr * 1.4f, 0xFFF2F2F4.toInt(), 0xFF9A9AA0.toInt(), Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y, rr, fill)
            fill.shader = null
            fill.color = 0xFF3A3A40.toInt()
            canvas.drawCircle(x, y, rr * 0.28f, fill)
        }
    }

    private fun drawReel(canvas: Canvas, cx: Float, cy: Float, w: Float, pack: Float, angle: Float, plastic: Int, cover: Bitmap?) {
        val reel = w * ReelDeck.REEL_R
        fill.color = ColorUtils.setAlphaComponent(plastic, 0x1A)
        canvas.drawCircle(cx, cy, reel, fill)
        val packR = reel * pack
        fill.shader = RadialGradient(
            cx, cy, packR, intArrayOf(0xFF7A5238.toInt(), 0xFF4A2F1E.toInt(), 0xFF2E1C11.toInt()), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, packR, fill)
        fill.shader = null
        line.color = 0x1F000000
        line.strokeWidth = w * 0.0012f
        var groove = reel * ReelDeck.LABEL_RING + reel * 0.035f
        while (groove < packR) {
            canvas.drawCircle(cx, cy, groove, line)
            groove += reel * 0.035f
        }
        stroke(canvas, 0x1AFFFFFF, w * 0.0015f) { drawCircle(cx, cy, packR, it) }
        canvas.save()
        canvas.rotate(angle, cx, cy)
        val outer = reel * ReelDeck.SPOKE_OUTER
        val inner = reel * ReelDeck.SPOKE_INNER
        for (i in 0 until ReelDeck.SPOKES) {
            val from = i * 360f / ReelDeck.SPOKES - ReelDeck.SPOKE_SWEEP / 2f
            path.reset()
            box.set(cx - outer, cy - outer, cx + outer, cy + outer)
            path.arcTo(box, from, ReelDeck.SPOKE_SWEEP, true)
            box.set(cx - inner, cy - inner, cx + inner, cy + inner)
            path.arcTo(box, from + ReelDeck.SPOKE_SWEEP, -ReelDeck.SPOKE_SWEEP, false)
            path.close()
            fill.color = ColorUtils.setAlphaComponent(plastic, 0x29)
            canvas.drawPath(path, fill)
            stroke(canvas, 0x38FFFFFF, w * 0.002f) { drawPath(path, it) }
        }
        // The cover at the centre, turning with the reel.
        val labelR = reel * ReelDeck.LABEL
        if (cover != null) {
            val scale = labelR * 2f / minOf(cover.width, cover.height)
            labelMatrix.reset()
            labelMatrix.postTranslate(-cover.width / 2f, -cover.height / 2f)
            labelMatrix.postScale(scale, scale)
            labelMatrix.postTranslate(cx, cy)
            picture.shader = shaderFor(cover).apply { setLocalMatrix(labelMatrix) }
            canvas.drawCircle(cx, cy, labelR, picture)
            picture.shader = null
        } else {
            fill.color = mix(plastic, BLACK, 0.5f)
            canvas.drawCircle(cx, cy, labelR, fill)
        }
        canvas.restore()
        stroke(canvas, 0x73FFFFFF, w * 0.004f) { drawCircle(cx, cy, reel, it) }
        stroke(canvas, 0x24FFFFFF, w * 0.002f) { drawCircle(cx, cy, reel * 0.965f, it) }
        val ringW = reel * (ReelDeck.LABEL_RING - ReelDeck.LABEL)
        stroke(canvas, 0xFF151517.toInt(), ringW) { drawCircle(cx, cy, labelR + ringW / 2f, it) }
        stroke(canvas, 0x2EFFFFFF, w * 0.0015f) { drawCircle(cx, cy, reel * ReelDeck.LABEL_RING, it) }
        val cap = reel * ReelDeck.CAP
        fill.shader = RadialGradient(
            cx - cap * 0.3f, cy - cap * 0.3f, cap * 1.4f,
            intArrayOf(0xFFF4F4F6.toInt(), 0xFF9C9CA2.toInt(), 0xFF6A6A70.toInt()), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, cap, fill)
        fill.shader = null
        stroke(canvas, 0x73000000, cap * 0.12f) { drawCircle(cx, cy, cap, it) }
    }

    private fun drawCassetteHub(canvas: Canvas, x: Float, y: Float, hub: Float, angle: Float) {
        fill.color = 0xFFCFCFD4.toInt()
        canvas.drawCircle(x, y, hub, fill)
        fill.color = 0xFF17171A.toInt()
        canvas.drawCircle(x, y, hub * 0.80f, fill)
        line.color = 0xFFF4F4F6.toInt()
        line.strokeWidth = hub * 0.16f
        val turn = Math.toRadians(angle.toDouble())
        for (i in 0 until 6) {
            val a = turn + i * Math.PI / 3.0
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            canvas.drawLine(x + c * hub * 0.42f, y + s * hub * 0.42f, x + c * hub * 0.72f, y + s * hub * 0.72f, line)
        }
        fill.color = 0xFFBFC0C4.toInt()
        canvas.drawCircle(x, y, hub * 0.26f, fill)
        fill.color = 0xFF2A2A2E.toInt()
        canvas.drawCircle(x, y, hub * 0.11f, fill)
    }

    private fun drawScrew(canvas: Canvas, x: Float, y: Float, r: Float) {
        fill.shader = RadialGradient(x - r * 0.35f, y - r * 0.35f, r * 1.5f, 0xFFEDEDF0.toInt(), 0xFF85858B.toInt(), Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, r, fill)
        fill.shader = null
        stroke(canvas, 0x8C000000.toInt(), r * 0.18f) { drawCircle(x, y, r, it) }
        line.color = 0xFF34343A.toInt()
        line.strokeWidth = r * 0.22f
        val arm = r * 0.55f
        canvas.drawLine(x - arm, y, x + arm, y, line)
        canvas.drawLine(x, y - arm, x, y + arm, line)
    }

    private fun windowBox(l: Float, t: Float, w: Float) {
        val h = w / CassetteFace.ASPECT
        box.set(l + w * CassetteFace.WINDOW_LEFT, t + h * CassetteFace.WINDOW_TOP, l + w * CassetteFace.WINDOW_RIGHT, t + h * CassetteFace.WINDOW_BOTTOM)
    }

    /** Strokes with [colour] at [width] through [draw]. */
    private inline fun stroke(canvas: Canvas, colour: Int, width: Float, draw: Canvas.(Paint) -> Unit) {
        line.color = colour
        line.strokeWidth = width
        canvas.draw(line)
    }

    private fun mix(a: Int, b: Int, amount: Float): Int = ColorUtils.blendARGB(a, b, amount)

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
    }
}
