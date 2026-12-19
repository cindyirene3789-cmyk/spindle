package com.cindy.spindle.desktop.share

import com.music.bitchord.ui.player.CassetteFace
import com.music.bitchord.ui.player.ReelDeck
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The cassette and the reel-to-reel deck for the computer app's share clip, in
 * Skia: the phone's TapeDeckPainter drawn from the same measurements
 * ([CassetteFace], [ReelDeck]) so the clips look alike. Not thread-safe: one
 * painter per drawing thread.
 */
internal class TapeDeckSkia {
    private val fill = Paint().apply { isAntiAlias = true }
    private val line = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.STROKE
        strokeCap = PaintStrokeCap.ROUND
        strokeJoin = PaintStrokeJoin.ROUND
    }
    private var box = Rect.makeWH(0f, 0f)

    /**
     * Everything on the cassette that stays still, [w] wide with its top left at
     * ([l], [t]): the shell, the screws, the cover as its label ([fallback] when
     * there is none), the strip at the foot and the empty window.
     */
    fun drawCassetteStill(canvas: Canvas, l: Float, t: Float, w: Float, shell: Int, cover: Image?, fallback: Int) {
        val h = w / CassetteFace.ASPECT
        val bodyH = h * 0.985f
        val r = w * CassetteFace.CORNER
        fill.shader = null
        fill.color = 0x73000000
        canvas.drawRRect(RRect.makeLTRB(l, t + h * 0.015f, l + w, t + h, r), fill)
        fill.shader = linear(0f, t, 0f, t + bodyH, intArrayOf(mix(shell, WHITE, 0.12f), shell, mix(shell, BLACK, 0.30f)))
        canvas.drawRRect(RRect.makeLTRB(l, t, l + w, t + bodyH, r), fill)
        fill.shader = null
        line.strokeWidth = w * CassetteFace.RIM
        line.shader = linear(0f, t, 0f, t + bodyH, intArrayOf(0x99FFFFFF.toInt(), 0x24FFFFFF, 0x61FFFFFF))
        val rim = line.strokeWidth / 2f
        canvas.drawRRect(RRect.makeLTRB(l + rim, t + rim, l + w - rim, t + bodyH - rim, r - rim), line)
        line.shader = null
        val inset = w * CassetteFace.FRAME_INSET
        val frameR = r * 0.6f
        stroke(0x66000000, w * 0.004f) { canvas.drawRRect(RRect.makeLTRB(l + inset, t + inset, l + w - inset, t + bodyH - inset, frameR), it) }
        val i2 = inset + w * 0.004f
        stroke(0x1AFFFFFF, w * 0.003f) { canvas.drawRRect(RRect.makeLTRB(l + i2, t + i2, l + w - i2, t + bodyH - i2, frameR), it) }

        box = Rect.makeLTRB(l + w * CassetteFace.LABEL_LEFT, t + h * CassetteFace.LABEL_TOP, l + w * CassetteFace.LABEL_RIGHT, t + h * CassetteFace.LABEL_BOTTOM)
        val labelR = w * CassetteFace.LABEL_CORNER
        val label = RRect.makeLTRB(box.left, box.top, box.right, box.bottom, labelR)
        if (cover != null) {
            // The cover cropped to the label's shape, filling it.
            val scale = maxOf(box.width / cover.width, box.height / cover.height)
            fill.shader = coverShader(cover, scale, 0f, (box.left + box.right) / 2f, (box.top + box.bottom) / 2f)
            canvas.drawRRect(label, fill)
            fill.shader = null
        } else {
            fill.color = fallback
            canvas.drawRRect(label, fill)
        }
        stroke(0x73000000, w * 0.004f) { canvas.drawRRect(label, it) }

        val strip = PathBuilder()
            .moveTo(l + w * CassetteFace.STRIP_BOTTOM_LEFT, t + bodyH)
            .lineTo(l + w * CassetteFace.STRIP_TOP_LEFT, t + h * CassetteFace.STRIP_TOP)
            .lineTo(l + w * CassetteFace.STRIP_TOP_RIGHT, t + h * CassetteFace.STRIP_TOP)
            .lineTo(l + w * CassetteFace.STRIP_BOTTOM_RIGHT, t + bodyH)
            .closePath()
            .detach()
        fill.color = mix(shell, BLACK, 0.32f)
        canvas.drawPath(strip, fill)
        stroke(0x29FFFFFF, w * 0.003f) { canvas.drawPath(strip, it) }
        val holesY = t + h * CassetteFace.HOLES_Y
        for (x in CassetteFace.ROUND_HOLES_X) {
            fill.color = 0xFF0B0B0C.toInt()
            canvas.drawCircle(l + w * x, holesY, w * CassetteFace.ROUND_HOLE_R, fill)
            stroke(0x33FFFFFF, w * 0.003f) { canvas.drawCircle(l + w * x, holesY, w * CassetteFace.ROUND_HOLE_R, it) }
        }
        val side = w * CassetteFace.SQUARE_HOLE
        for (x in CassetteFace.SQUARE_HOLES_X) {
            val hole = RRect.makeLTRB(l + w * x - side / 2f, holesY - side / 2f, l + w * x + side / 2f, holesY + side / 2f, side * 0.2f)
            fill.color = 0xFF0B0B0C.toInt()
            canvas.drawRRect(hole, fill)
            stroke(0x33FFFFFF, w * 0.003f) { canvas.drawRRect(hole, it) }
        }
        drawScrew(canvas, l + w * 0.5f, t + h * CassetteFace.BOTTOM_SCREW_Y, w * CassetteFace.BOTTOM_SCREW_R)
        val screws = CassetteFace.SCREWS
        for (i in screws.indices step 2) drawScrew(canvas, l + w * screws[i], t + h * screws[i + 1], w * CassetteFace.SCREW_R)

        windowBox(l, t, w)
        fill.color = 0xF20E0E10.toInt()
        canvas.drawRRect(RRect.makeLTRB(box.left, box.top, box.right, box.bottom, box.height / 2f), fill)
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
        val winH = box.height
        val cy = (box.top + box.bottom) / 2f
        val leftX = l + w * CassetteFace.LEFT_REEL_X
        val rightX = l + w * CassetteFace.RIGHT_REEL_X
        val window = RRect.makeLTRB(box.left, box.top, box.right, box.bottom, winH / 2f)
        canvas.save()
        canvas.clipPath(PathBuilder().addRRect(window, PathDirection.CLOCKWISE, 0).detach(), ClipMode.INTERSECT, true)
        for ((x, share) in listOf(leftX to leftPack, rightX to rightPack)) {
            val r = winH * share
            fill.shader = radial(x, cy, r.coerceAtLeast(1f), intArrayOf(0xFF6E4A33.toInt(), 0xFF3A2416.toInt()))
            canvas.drawCircle(x, cy, r, fill)
            fill.shader = null
            stroke(0x4DFFFFFF, winH * 0.025f) { canvas.drawCircle(x, cy, winH * CassetteFace.FULL_PACK, it) }
        }
        line.color = 0xFF5A3A26.toInt()
        line.strokeWidth = winH * 0.03f
        canvas.drawLine(leftX, cy + winH * leftPack, rightX, cy + winH * rightPack, line)
        canvas.restore()
        stroke(0x42FFFFFF, w * 0.004f) { canvas.drawRRect(window, it) }
        val hub = winH * CassetteFace.HUB
        drawCassetteHub(canvas, leftX, cy, hub, leftAngle)
        drawCassetteHub(canvas, rightX, cy, hub, rightAngle)
        line.color = 0x1FFFFFFF
        line.strokeWidth = winH * 0.05f
        canvas.drawLine(box.left + box.width * 0.08f, box.top + winH * 0.22f, box.left + box.width * 0.30f, box.top + winH * 0.22f, line)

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
     * The whole reel-to-reel deck, [w] wide with its top left at ([l], [t]): the
     * reels holding [leftPack] and [rightPack] (shares of a reel's radius) turned
     * to their angles with [cover] under their metal, the tape threaded past the
     * rollers and the head, the running light on. [tint] warms the metal a
     * little where there is no cover.
     */
    fun drawReelDeck(
        canvas: Canvas, l: Float, t: Float, w: Float, tint: Int, cover: Image?,
        leftPack: Float, rightPack: Float, leftAngle: Float, rightAngle: Float,
    ) {
        val reel = w * ReelDeck.REEL_R
        val lx = l + w * ReelDeck.LEFT_X
        val ly = t + w * ReelDeck.LEFT_Y
        val rx = l + w * ReelDeck.RIGHT_X
        val ry = t + w * ReelDeck.RIGHT_Y
        fill.shader = null
        for ((x, y) in listOf(lx to ly, rx to ry)) {
            fill.color = 0x2E000000
            canvas.drawCircle(x, y + w * 0.016f, reel * 1.04f, fill)
            fill.color = 0x52000000
            canvas.drawCircle(x, y + w * 0.008f, reel, fill)
        }
        val points = ReelDeck.tapePath(leftPack, rightPack)
        val tapePath = PathBuilder().apply {
            moveTo(l + w * points[0], t + w * points[1])
            for (i in 2 until points.size step 2) lineTo(l + w * points[i], t + w * points[i + 1])
        }.detach()
        drawTape(canvas, tapePath, w)

        val rollers = ReelDeck.ROLLERS
        val r = ReelDeck.ROLLER_R
        // The head and the light sit square to the stretch of tape between the middle and top rollers.
        val tilt = Math.toDegrees(atan2((rollers[4] - r - (rollers[2] + r)).toDouble(), (rollers[3] - rollers[5]).toDouble())).toFloat()
        drawHead(canvas, l + w * ReelDeck.HEAD_X, t + w * ReelDeck.HEAD_Y, w, tilt)
        drawRunningLight(canvas, l + w * ReelDeck.LIGHT_X, t + w * ReelDeck.LIGHT_Y, w, tilt)
        for (i in rollers.indices step 2) drawRoller(canvas, l + w * rollers[i], t + w * rollers[i + 1], w * r)

        val metal = mix(0xFF9A9AA0.toInt(), tint, 0.25f)
        drawReelFace(canvas, lx, ly, w, leftPack, leftAngle, metal, cover, tapePath)
        drawReelFace(canvas, rx, ry, w, rightPack, rightAngle, metal, cover, tapePath)
    }

    private fun drawTape(canvas: Canvas, tapePath: Path, w: Float) {
        stroke(TAPE, w * 0.0045f) { canvas.drawPath(tapePath, it) }
        stroke(0x38FFFFFF, w * 0.0012f) { canvas.drawPath(tapePath, it) }
    }

    private fun drawRoller(canvas: Canvas, x: Float, y: Float, r: Float) {
        fill.shader = null
        fill.color = 0x66000000
        canvas.drawCircle(x + r * 0.18f, y + r * 0.30f, r * 1.12f, fill)
        fill.shader = radial(x - r * 0.35f, y - r * 0.35f, r * 1.6f, intArrayOf(0xFFF6F6F8.toInt(), 0xFFB4B4BA.toInt(), 0xFF7C7C82.toInt()))
        canvas.drawCircle(x, y, r, fill)
        fill.shader = null
        stroke(0x4D000000, r * 0.08f) { canvas.drawCircle(x, y, r, it) }
        fill.color = 0xFF1A1A1D.toInt()
        canvas.drawCircle(x, y, r * 0.30f, fill)
        fill.color = 0xFF55555B.toInt()
        canvas.drawCircle(x - r * 0.55f, y - r * 0.30f, r * 0.10f, fill)
        canvas.drawCircle(x + r * 0.55f, y - r * 0.30f, r * 0.10f, fill)
    }

    /** The head: a silver bracket on the tape's left, the head face it runs over, and the pressure pad on its right. */
    private fun drawHead(canvas: Canvas, cx: Float, cy: Float, w: Float, tilt: Float) {
        val hw = w * ReelDeck.HEAD_W
        val hh = w * ReelDeck.HEAD_H
        canvas.save()
        rotateAbout(canvas, tilt, cx, cy)
        fill.shader = null
        var b = Rect.makeLTRB(cx - hw * 0.62f, cy - hh * 0.40f, cx - hw * 0.08f, cy + hh * 0.40f)
        fill.color = 0x59000000
        canvas.drawRRect(RRect.makeLTRB(b.left + hw * 0.04f, b.top + hw * 0.06f, b.right + hw * 0.04f, b.bottom + hw * 0.06f, hw * 0.08f), fill)
        fill.shader = linear(b.left, 0f, b.right, 0f, intArrayOf(0xFFDCDCE0.toInt(), 0xFFA4A4AA.toInt(), 0xFF8A8A90.toInt()))
        canvas.drawRRect(RRect.makeLTRB(b.left, b.top, b.right, b.bottom, hw * 0.08f), fill)
        fill.shader = null
        fill.color = 0xFF3A3A3F.toInt()
        for (dy in floatArrayOf(-0.24f, 0.24f)) canvas.drawCircle(b.left + hw * 0.14f, cy + hh * dy, hw * 0.05f, fill)
        b = Rect.makeLTRB(cx - hw * 0.16f, cy - hh * 0.28f, cx + hw * 0.02f, cy + hh * 0.28f)
        fill.shader = linear(b.left, 0f, b.right, 0f, intArrayOf(0xFFF4F4F6.toInt(), 0xFFCFCFD4.toInt()))
        canvas.drawRRect(RRect.makeLTRB(b.left, b.top, b.right, b.bottom, hw * 0.05f), fill)
        fill.shader = null
        val face = b
        stroke(0xFF4A4A50.toInt(), w * 0.0015f) { canvas.drawLine(face.left, cy, face.right, cy, it) }
        val frameL = cx + hw * 0.04f
        val frameT = cy - hh * 0.46f
        val frameR = cx + hw * 0.52f
        val frameB = cy + hh * 0.46f
        fill.color = 0x59000000
        canvas.drawRRect(RRect.makeLTRB(frameL + hw * 0.04f, frameT + hw * 0.06f, frameR + hw * 0.04f, frameB + hw * 0.06f, hw * 0.06f), fill)
        fill.color = 0xFF1C1C20.toInt()
        val frame = RRect.makeLTRB(frameL, frameT, frameR, frameB, hw * 0.06f)
        canvas.drawRRect(frame, fill)
        stroke(0xFF8E8E94.toInt(), w * 0.0015f) { canvas.drawRRect(frame, it) }
        val padL = frameL + hw * 0.03f
        val padT = cy - hh * 0.26f
        val padR = frameL + hw * 0.22f
        val padB = cy + hh * 0.26f
        fill.color = 0xFFD9BF8C.toInt()
        canvas.drawRect(Rect.makeLTRB(padL, padT, padR, padB), fill)
        fill.color = 0xFFA98E5E.toInt()
        var y = padT + hh * 0.05f
        var row = 0
        while (y < padB) {
            var x = padL + hw * if (row % 2 == 0) 0.04f else 0.08f
            while (x < padR) {
                canvas.drawCircle(x, y, hw * 0.012f, fill)
                x += hw * 0.08f
            }
            y += hh * 0.06f
            row++
        }
        val arc = Rect.makeLTRB(frameR - hw * 0.40f, cy - hh * 0.36f, frameR - hw * 0.08f, cy + hh * 0.36f)
        stroke(0xFFC08A55.toInt(), w * 0.002f) { canvas.drawArc(arc.left, arc.top, arc.right, arc.bottom, -55f, 110f, false, it) }
        canvas.restore()
    }

    /** The small dark panel with its green running light and two dim red ones. */
    private fun drawRunningLight(canvas: Canvas, cx: Float, cy: Float, w: Float, tilt: Float) {
        val pw = w * 0.064f
        val ph = w * 0.032f
        val corner = w * 0.006f
        canvas.save()
        rotateAbout(canvas, tilt, cx, cy)
        fill.shader = null
        fill.color = 0x59000000
        canvas.drawRRect(RRect.makeLTRB(cx - pw / 2f + w * 0.003f, cy - ph / 2f + w * 0.004f, cx + pw / 2f + w * 0.003f, cy + ph / 2f + w * 0.004f, corner), fill)
        fill.color = 0xFF1E1F22.toInt()
        canvas.drawRRect(RRect.makeLTRB(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f, corner), fill)
        val gx = cx - pw / 2f + pw * 0.28f
        fill.shader = radial(gx, cy, w * 0.018f, intArrayOf(0x8C6CFF8E.toInt(), 0x006CFF8E))
        canvas.drawCircle(gx, cy, w * 0.018f, fill)
        fill.shader = null
        fill.color = 0xFF5DF07E.toInt()
        canvas.drawCircle(gx, cy, w * 0.0065f, fill)
        fill.color = 0xFF5A1E1E.toInt()
        for (k in 0..1) canvas.drawCircle(cx - pw / 2f + pw * (0.58f + k * 0.22f), cy, w * 0.0042f, fill)
        canvas.restore()
    }

    /**
     * One reel centred at ([cx], [cy]): the cover turned by [angle] under brushed
     * metal with a fixed sheen, the three windows onto its tape pack ([pack] of the
     * radius) and the tape, the rim and the spindle cap. [metal] stands in for a
     * missing cover.
     */
    private fun drawReelFace(canvas: Canvas, cx: Float, cy: Float, w: Float, pack: Float, angle: Float, metal: Int, cover: Image?, tapePath: Path) {
        val reel = w * ReelDeck.REEL_R
        val face = reel * ReelDeck.RIM
        fill.shader = null
        if (cover != null) {
            fill.shader = coverShader(cover, face * 2f / minOf(cover.width, cover.height), angle, cx, cy)
            canvas.drawCircle(cx, cy, face, fill)
            fill.shader = null
        } else {
            fill.color = metal
            canvas.drawCircle(cx, cy, face, fill)
        }
        // The light falls one way whatever the reel does, so the sheen doesn't turn.
        fill.shader = sweep(cx, cy, intArrayOf(0x85E8E8EC.toInt(), 0x4D8A8A90, 0x75E8E8EC, 0x5C4A4A50, 0x85E8E8EC.toInt()))
        canvas.drawCircle(cx, cy, face, fill)
        fill.shader = null
        var ring = reel * ReelDeck.CAP * 1.5f
        var n = 0
        while (ring < face) {
            val r = ring
            stroke(if (n % 2 == 0) 0x1CFFFFFF else 0x14000000, w * 0.0011f) { canvas.drawCircle(cx, cy, r, it) }
            ring += reel * 0.012f
            n++
        }

        val windowShape = PathBuilder()
        val inner = reel * ReelDeck.HUB
        val sweep = ReelDeck.WINDOW_SWEEP
        val outerBox = Rect.makeLTRB(cx - face, cy - face, cx + face, cy + face)
        val innerBox = Rect.makeLTRB(cx - inner, cy - inner, cx + inner, cy + inner)
        for (k in 0 until ReelDeck.WINDOWS) {
            val from = angle + WINDOW_START + k * 360f / ReelDeck.WINDOWS
            windowShape.arcTo(outerBox, from, sweep, true)
            windowShape.arcTo(innerBox, from + sweep, -sweep, false)
            windowShape.closePath()
        }
        val windows = windowShape.detach()
        canvas.save()
        canvas.clipPath(windows, ClipMode.INTERSECT, true)
        canvas.drawPaint(Paint().apply { color = 0xFF070708.toInt() })
        val packR = reel * pack
        fill.shader = radial(cx, cy, packR, intArrayOf(0xFF8C5E3E.toInt(), 0xFF6B4329.toInt(), 0xFF3E2716.toInt()))
        canvas.drawCircle(cx, cy, packR, fill)
        fill.shader = null
        var groove = inner
        var g = 0
        while (groove < packR) {
            // Uneven winding: a lighter or darker turn every few.
            val shade = if (g % 3 == 0) 0x12FFFFFF else withAlpha(BLACK, ((0.16f + (g % 5) * 0.02f) * 255).toInt())
            val r = groove
            stroke(shade, w * 0.0011f) { canvas.drawCircle(cx, cy, r, it) }
            groove += reel * 0.013f
            g++
        }
        if (packR > inner) {
            for (k in 0..2) {
                val sr = inner + (packR - inner) * (0.30f + 0.22f * k)
                stroke(0x66E0AE84, w * 0.0022f) { canvas.drawArc(cx - sr, cy - sr, cx + sr, cy + sr, angle + 200f + k * 120f, 24f, false, it) }
            }
        }
        stroke(0xBFC98B5E.toInt(), w * 0.0022f) { canvas.drawCircle(cx, cy, packR, it) }
        drawTape(canvas, tapePath, w)
        canvas.restore()
        stroke(0x73000000, w * 0.004f) { canvas.drawPath(windows, it) }
        stroke(0x80FFFFFF.toInt(), w * 0.0016f) { canvas.drawPath(windows, it) }

        val rimW = reel * (1f - ReelDeck.RIM)
        line.shader = linear(
            cx - reel, cy - reel, cx + reel, cy + reel,
            intArrayOf(0xFFF4F4F7.toInt(), 0xFFA2A2A8.toInt(), 0xFFE4E4E8.toInt(), 0xFF707077.toInt()),
        )
        line.strokeWidth = rimW
        canvas.drawCircle(cx, cy, reel - rimW / 2f, line)
        line.shader = null
        stroke(0x66000000, w * 0.0016f) { canvas.drawCircle(cx, cy, face, it) }
        stroke(0x8CFFFFFF.toInt(), w * 0.0016f) { canvas.drawCircle(cx, cy, reel - w * 0.0008f, it) }

        val cap = reel * ReelDeck.CAP
        fill.color = 0x59000000
        canvas.drawCircle(cx, cy + cap * 0.18f, cap * 1.15f, fill)
        fill.shader = radial(cx - cap * 0.3f, cy - cap * 0.3f, cap * 1.5f, intArrayOf(0xFFF6F6F8.toInt(), 0xFFA6A6AC.toInt(), 0xFF6C6C72.toInt()))
        canvas.drawCircle(cx, cy, cap, fill)
        fill.shader = null
        for (k in 0 until 3) {
            // Straight up at rest, as in the player.
            val a = Math.toRadians((angle + k * 120f - 90f).toDouble())
            stroke(0xFF1C1C20.toInt(), cap * 0.30f) {
                canvas.drawLine(cx, cy, cx + cos(a).toFloat() * cap * 0.78f, cy + sin(a).toFloat() * cap * 0.78f, it)
            }
        }
        fill.color = 0xFF111113.toInt()
        canvas.drawCircle(cx, cy, cap * 0.22f, fill)
        stroke(0x80000000.toInt(), cap * 0.10f) { canvas.drawCircle(cx, cy, cap, it) }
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
        fill.shader = radial(x - r * 0.35f, y - r * 0.35f, r * 1.5f, intArrayOf(0xFFEDEDF0.toInt(), 0xFF85858B.toInt()))
        canvas.drawCircle(x, y, r, fill)
        fill.shader = null
        stroke(0x8C000000.toInt(), r * 0.18f) { canvas.drawCircle(x, y, r, it) }
        line.color = 0xFF34343A.toInt()
        line.strokeWidth = r * 0.22f
        val arm = r * 0.55f
        canvas.drawLine(x - arm, y, x + arm, y, line)
        canvas.drawLine(x, y - arm, x, y + arm, line)
    }

    private fun windowBox(l: Float, t: Float, w: Float) {
        val h = w / CassetteFace.ASPECT
        box = Rect.makeLTRB(l + w * CassetteFace.WINDOW_LEFT, t + h * CassetteFace.WINDOW_TOP, l + w * CassetteFace.WINDOW_RIGHT, t + h * CassetteFace.WINDOW_BOTTOM)
    }

    /** [cover] scaled by [scale] about its centre, turned by [angle], centred on ([cx], [cy]). */
    private fun coverShader(cover: Image, scale: Float, angle: Float, cx: Float, cy: Float): Shader =
        cover.makeShader(
            FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR,
            Matrix33.makeTranslate(cx, cy)
                .makeConcat(Matrix33.makeRotate(angle))
                .makeConcat(Matrix33.makeScale(scale, scale))
                .makeConcat(Matrix33.makeTranslate(-cover.width / 2f, -cover.height / 2f)),
        )

    private fun rotateAbout(canvas: Canvas, degrees: Float, x: Float, y: Float) {
        canvas.translate(x, y)
        canvas.rotate(degrees)
        canvas.translate(-x, -y)
    }

    /** Strokes with [colour] at [width] through [draw]. */
    private inline fun stroke(colour: Int, width: Float, draw: (Paint) -> Unit) {
        line.color = colour
        line.strokeWidth = width
        draw(line)
    }

    private companion object {
        const val TAPE = 0xFFB07A4E.toInt()
        /** Where a reel's first window starts at rest, as in the player. */
        const val WINDOW_START = 190f
    }
}
