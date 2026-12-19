package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.settings.VinylAppearance
import kotlin.math.atan2

/**
 * The reel-to-reel version of the vinyl layout: a deck stood on end, two
 * brushed-metal reels with the cover printed under the metal, each with three
 * windows onto its tape. The tape runs off the lower reel, past the rollers and
 * the head, onto the upper one as the song goes on ([progress]), each reel
 * turning at the speed tape at its size would. Dragging across it scrubs, as on
 * the cassette.
 */
@Composable
internal fun ReelToReel(
    artwork: Any?,
    trackKey: String,
    style: VinylAppearance,
    palette: Color,
    spin: Boolean,
    progress: () -> Float,
    modifier: Modifier,
    labelPlacement: ((LayoutCoordinates, () -> Float) -> Unit)? = null,
    coverAlpha: () -> Float = { 1f },
    mountTopInset: Int = 0,
    maxDiscBottom: Float? = null,
    landscape: Boolean = false,
    wholeDisc: Boolean = false,
) {
    val travel = rememberTapeTravel(spin, trackKey, REEL_TAPE_SPEED)
    val tint = shellColour(style, palette)
    BoxWithConstraints(modifier) {
        val frame = tapeFrame(
            maxWidth.value, maxHeight.value, LocalDensity.current.density, ReelDeck.ASPECT,
            mountTopInset, maxDiscBottom, landscape, wholeDisc, fullScreen = false,
        )
        val w = frame.width
        val h = w * ReelDeck.HEIGHT
        Box(Modifier.offset(frame.left.dp, frame.top.dp).size(w.dp, h.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val p = progress().coerceIn(0f, 1f)
                drawDeck(tapePath(p), running = spin, tint = tint)
            }
            val coverSide = w * ReelDeck.REEL_R * ReelDeck.RIM * 2f
            for (left in listOf(true, false)) {
                val angle: () -> Float = {
                    val p = progress().coerceIn(0f, 1f)
                    reelAngle(travel, p, if (left) ReelDeck.leftPack(p) else ReelDeck.rightPack(p))
                }
                val cx = w * if (left) ReelDeck.LEFT_X else ReelDeck.RIGHT_X
                val cy = w * if (left) ReelDeck.LEFT_Y else ReelDeck.RIGHT_Y
                AsyncImage(
                    model = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .offset((cx - coverSide / 2f).dp, (cy - coverSide / 2f).dp)
                        .size(coverSide.dp)
                        .graphicsLayer {
                            rotationZ = angle()
                            alpha = coverAlpha()
                        }
                        .clip(CircleShape)
                        .then(
                            if (left && labelPlacement != null) {
                                Modifier.onGloballyPositioned { labelPlacement(it, angle) }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
            // Reads no state, so it is drawn once rather than every frame the reels turn.
            Canvas(Modifier.fillMaxSize()) {
                drawBrushedMetal(ReelDeck.LEFT_X, ReelDeck.LEFT_Y)
                drawBrushedMetal(ReelDeck.RIGHT_X, ReelDeck.RIGHT_Y)
            }
            Canvas(Modifier.fillMaxSize()) {
                val p = progress().coerceIn(0f, 1f)
                val tape = tapePath(p)
                val leftPack = ReelDeck.leftPack(p)
                val rightPack = ReelDeck.rightPack(p)
                drawReelFace(ReelDeck.LEFT_X, ReelDeck.LEFT_Y, leftPack, reelAngle(travel, p, leftPack), tape)
                drawReelFace(ReelDeck.RIGHT_X, ReelDeck.RIGHT_Y, rightPack, reelAngle(travel, p, rightPack), tape)
            }
        }
    }
}

/**
 * How far round a reel holding [pack] (of its radius) has turned, in degrees.
 * The tape moves at one speed, so the emptier reel turns faster; a scrub turns
 * both with the song.
 */
private fun reelAngle(travel: MutableFloatState, progress: Float, pack: Float): Float =
    travel.floatValue * ReelDeck.EMPTY_PACK / pack * DEGREES_PER_RADIAN + progress * 1080f

private fun DrawScope.tapePath(progress: Float): Path {
    val w = size.width
    val points = ReelDeck.tapePath(ReelDeck.leftPack(progress), ReelDeck.rightPack(progress))
    return Path().apply {
        moveTo(w * points[0], w * points[1])
        for (i in 2 until points.size step 2) lineTo(w * points[i], w * points[i + 1])
    }
}

internal fun DrawScope.drawTape(tape: Path, w: Float = size.width) {
    drawPath(tape, TAPE, style = Stroke(w * 0.0045f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(tape, Color.White.copy(alpha = 0.22f), style = Stroke(w * 0.0012f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * Everything under the covers: the reels' shadows, the tape, the rollers, the
 * head and the running light (lit while [running]), then a plain metal disc
 * where each cover goes, so a cover still loading leaves no hole.
 */
private fun DrawScope.drawDeck(tape: Path, running: Boolean, tint: Color) {
    val w = size.width
    val reel = w * ReelDeck.REEL_R
    val reels = listOf(Offset(w * ReelDeck.LEFT_X, w * ReelDeck.LEFT_Y), Offset(w * ReelDeck.RIGHT_X, w * ReelDeck.RIGHT_Y))
    for (c in reels) {
        drawCircle(Color.Black.copy(alpha = 0.18f), radius = reel * 1.04f, center = c + Offset(0f, w * 0.016f))
        drawCircle(Color.Black.copy(alpha = 0.32f), radius = reel, center = c + Offset(0f, w * 0.008f))
    }
    drawTape(tape)

    val rollers = ReelDeck.ROLLERS
    val r = ReelDeck.ROLLER_R
    // The head and the light sit square to the stretch of tape between the middle and top rollers.
    val tilt = atan2(rollers[4] - r - (rollers[2] + r), rollers[3] - rollers[5]) * DEGREES_PER_RADIAN
    drawHead(Offset(w * ReelDeck.HEAD_X, w * ReelDeck.HEAD_Y), tilt)
    drawRunningLight(Offset(w * ReelDeck.LIGHT_X, w * ReelDeck.LIGHT_Y), tilt, running)
    for (i in rollers.indices step 2) drawRoller(Offset(w * rollers[i], w * rollers[i + 1]), w * r)

    val metal = lerp(Color(Steel.T5), tint, 0.25f)
    for (c in reels) drawCircle(metal, radius = reel * ReelDeck.RIM, center = c)
}

internal fun DrawScope.drawRoller(c: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = 0.40f), radius = r * 1.12f, center = c + Offset(r * 0.18f, r * 0.30f))
    drawCircle(
        Brush.radialGradient(listOf(Color(Steel.T0), Color(Steel.T4), Color(Steel.T6)), center = c - Offset(r * 0.35f, r * 0.35f), radius = r * 1.6f),
        radius = r,
        center = c,
    )
    drawCircle(Color.Black.copy(alpha = 0.30f), radius = r, center = c, style = Stroke(r * 0.08f))
    drawCircle(Color(0xFF1A1A1D), radius = r * 0.30f, center = c)
    drawCircle(Color(Steel.T8), radius = r * 0.10f, center = c + Offset(-r * 0.55f, -r * 0.30f))
    drawCircle(Color(Steel.T8), radius = r * 0.10f, center = c + Offset(r * 0.55f, -r * 0.30f))
}

/** The head: a silver bracket on the tape's left, the head face it runs over, and the pressure pad on its right. */
internal fun DrawScope.drawHead(
    c: Offset,
    tilt: Float,
    w: Float = size.width,
    hw: Float = w * ReelDeck.HEAD_W,
    hh: Float = w * ReelDeck.HEAD_H,
) {
    rotate(tilt, pivot = c) {
        // Bracket.
        val bracket = Rect(c.x - hw * 0.62f, c.y - hh * 0.40f, c.x - hw * 0.08f, c.y + hh * 0.40f)
        drawRoundRect(Color.Black.copy(alpha = 0.35f), bracket.topLeft + Offset(hw * 0.04f, hw * 0.06f), bracket.size, CornerRadius(hw * 0.08f))
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(Steel.T2), Color(Steel.T4), Color(Steel.T6)), startX = bracket.left, endX = bracket.right),
            bracket.topLeft,
            bracket.size,
            CornerRadius(hw * 0.08f),
        )
        for (dy in listOf(-0.24f, 0.24f)) {
            drawCircle(Color(0xFF3A3A3F), radius = hw * 0.05f, center = Offset(bracket.left + hw * 0.14f, c.y + hh * dy))
        }
        // Head face, with its gap.
        val face = Rect(c.x - hw * 0.16f, c.y - hh * 0.28f, c.x + hw * 0.02f, c.y + hh * 0.28f)
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(Steel.T0), Color(Steel.T2)), startX = face.left, endX = face.right),
            face.topLeft,
            face.size,
            CornerRadius(hw * 0.05f),
        )
        drawLine(Color(Steel.T9), Offset(face.left, c.y), Offset(face.right, c.y), strokeWidth = w * 0.0015f)
        // Pressure pad in its dark frame.
        val frame = Rect(c.x + hw * 0.04f, c.y - hh * 0.46f, c.x + hw * 0.52f, c.y + hh * 0.46f)
        drawRoundRect(Color.Black.copy(alpha = 0.35f), frame.topLeft + Offset(hw * 0.04f, hw * 0.06f), frame.size, CornerRadius(hw * 0.06f))
        drawRoundRect(Color(0xFF1C1C20), frame.topLeft, frame.size, CornerRadius(hw * 0.06f))
        drawRoundRect(Color(Steel.T5), frame.topLeft, frame.size, CornerRadius(hw * 0.06f), style = Stroke(w * 0.0015f))
        val pad = Rect(frame.left + hw * 0.03f, c.y - hh * 0.26f, frame.left + hw * 0.22f, c.y + hh * 0.26f)
        drawRect(Color(0xFFD9BF8C), pad.topLeft, pad.size)
        var y = pad.top + hh * 0.05f
        var row = 0
        while (y < pad.bottom) {
            var x = pad.left + hw * if (row % 2 == 0) 0.04f else 0.08f
            while (x < pad.right) {
                drawCircle(Color(0xFFA98E5E), radius = hw * 0.012f, center = Offset(x, y))
                x += hw * 0.08f
            }
            y += hh * 0.06f
            row++
        }
        drawArc(
            Color(0xFFC08A55),
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(frame.right - hw * 0.40f, c.y - hh * 0.36f),
            size = Size(hw * 0.32f, hh * 0.72f),
            style = Stroke(w * 0.002f),
        )
    }
}

/** A small dark panel: green while the tape runs, with two dim red lights beside it. */
internal fun DrawScope.drawRunningLight(c: Offset, tilt: Float, running: Boolean, w: Float = size.width) {
    val panel = Size(w * 0.064f, w * 0.032f)
    rotate(tilt, pivot = c) {
        val tl = c - Offset(panel.width / 2f, panel.height / 2f)
        drawRoundRect(Color.Black.copy(alpha = 0.35f), tl + Offset(w * 0.003f, w * 0.004f), panel, CornerRadius(w * 0.006f))
        drawRoundRect(Color(0xFF1E1F22), tl, panel, CornerRadius(w * 0.006f))
        val green = Offset(tl.x + panel.width * 0.28f, c.y)
        if (running) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF6CFF8E).copy(alpha = 0.55f), Color.Transparent), center = green, radius = w * 0.018f),
                radius = w * 0.018f,
                center = green,
            )
        }
        drawCircle(if (running) Color(0xFF5DF07E) else Color(0xFF2C4A33), radius = w * 0.0065f, center = green)
        for (k in 0..1) {
            drawCircle(Color(0xFF5A1E1E), radius = w * 0.0042f, center = Offset(tl.x + panel.width * (0.58f + k * 0.22f), c.y))
        }
    }
}

/**
 * The metal over a reel's cover, centred at ([xShare], [yShare]) of the deck's
 * width: a sheen that stays put whatever the reel does, as light would, and fine
 * turned rings, which look the same at any angle.
 */
private fun DrawScope.drawBrushedMetal(xShare: Float, yShare: Float) {
    val w = size.width
    val c = Offset(w * xShare, w * yShare)
    val reel = w * ReelDeck.REEL_R
    val face = reel * ReelDeck.RIM
    drawCircle(
        Brush.sweepGradient(
            listOf(
                Color(Steel.T1).copy(alpha = 0.52f),
                Color(Steel.T6).copy(alpha = 0.30f),
                Color(Steel.T1).copy(alpha = 0.46f),
                Color(Steel.T9).copy(alpha = 0.36f),
                Color(Steel.T1).copy(alpha = 0.52f),
            ),
            center = c,
        ),
        radius = face,
        center = c,
    )
    var ring = reel * ReelDeck.CAP * 1.5f
    var n = 0
    while (ring < face) {
        drawCircle(
            if (n % 2 == 0) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f),
            radius = ring,
            center = c,
            style = Stroke(w * 0.0011f),
        )
        ring += reel * 0.012f
        n++
    }
}

/**
 * One reel's moving parts over its metal, centred at ([xShare], [yShare]) of the
 * deck's width: the three windows onto the tape pack ([pack] of the radius) and
 * the [tape] running into it, the rim, and the spindle cap. The windows, like
 * the cover beneath, turn by [angle].
 */
private fun DrawScope.drawReelFace(xShare: Float, yShare: Float, pack: Float, angle: Float, tape: Path) {
    val w = size.width
    val c = Offset(w * xShare, w * yShare)
    val reel = w * ReelDeck.REEL_R
    val face = reel * ReelDeck.RIM

    val windows = windowsPath(c, reel, angle)
    clipPath(windows) {
        drawRect(REEL_WINDOW)
        val packR = reel * pack
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF8C5E3E), Color(0xFF6B4329), Color(0xFF3E2716)), center = c, radius = packR),
            radius = packR,
            center = c,
        )
        var groove = reel * ReelDeck.HUB
        var g = 0
        while (groove < packR) {
            // Uneven winding: a lighter or darker turn every few.
            val shade = if (g % 3 == 0) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.16f + (g % 5) * 0.02f)
            drawCircle(shade, radius = groove, center = c, style = Stroke(w * 0.0011f))
            groove += reel * 0.013f
            g++
        }
        val hub = reel * ReelDeck.HUB
        if (packR > hub) {
            // A few streaks of light on the wound tape, so it can be seen to turn.
            rotate(angle, pivot = c) {
                for (k in 0..2) {
                    val sr = hub + (packR - hub) * (0.30f + 0.22f * k)
                    drawArc(
                        Color(0xFFE0AE84).copy(alpha = 0.40f),
                        startAngle = 200f + k * 120f,
                        sweepAngle = 24f,
                        useCenter = false,
                        topLeft = c - Offset(sr, sr),
                        size = Size(sr * 2f, sr * 2f),
                        style = Stroke(w * 0.0022f, cap = StrokeCap.Round),
                    )
                }
            }
        }
        drawCircle(Color(0xFFC98B5E).copy(alpha = 0.75f), radius = packR, center = c, style = Stroke(w * 0.0022f))
        drawTape(tape)
    }
    drawPath(windows, Color.Black.copy(alpha = 0.28f), style = Stroke(w * 0.004f))
    drawPath(windows, Color.White.copy(alpha = 0.60f), style = Stroke(w * 0.0016f))

    val rimW = reel * (1f - ReelDeck.RIM)
    drawCircle(
        Brush.linearGradient(
            listOf(Color(Steel.T0), Color(Steel.T4), Color(Steel.T1), Color(Steel.T7)),
            start = c - Offset(reel, reel),
            end = c + Offset(reel, reel),
        ),
        radius = reel - rimW / 2f,
        center = c,
        style = Stroke(rimW),
    )
    drawCircle(Color.Black.copy(alpha = 0.40f), radius = face, center = c, style = Stroke(w * 0.0016f))
    drawCircle(Color.White.copy(alpha = 0.55f), radius = reel - w * 0.0008f, center = c, style = Stroke(w * 0.0016f))

    val cap = reel * ReelDeck.CAP
    drawCircle(Color.Black.copy(alpha = 0.35f), radius = cap * 1.15f, center = c + Offset(0f, cap * 0.18f))
    drawCircle(
        Brush.radialGradient(listOf(Color(Steel.T0), Color(Steel.T4), Color(Steel.T7)), center = c - Offset(cap * 0.3f, cap * 0.3f), radius = cap * 1.5f),
        radius = cap,
        center = c,
    )
    rotate(angle, pivot = c) {
        for (k in 0 until 3) {
            rotate(k * 120f, pivot = c) {
                drawLine(Color(0xFF1C1C20), c, c - Offset(0f, cap * 0.78f), strokeWidth = cap * 0.30f, cap = StrokeCap.Round)
            }
        }
    }
    drawCircle(Color(0xFF111113), radius = cap * 0.22f, center = c)
    drawCircle(Color.Black.copy(alpha = 0.50f), radius = cap, center = c, style = Stroke(cap * 0.10f))
}

/** The three windows of a reel turned by [angle]: bands from the hub to the rim, [ReelDeck.WINDOW_SWEEP] degrees round. */
private fun windowsPath(c: Offset, reel: Float, angle: Float): Path {
    val outer = reel * ReelDeck.RIM
    val inner = reel * ReelDeck.HUB
    val sweep = ReelDeck.WINDOW_SWEEP
    return Path().apply {
        for (k in 0 until ReelDeck.WINDOWS) {
            val from = angle + WINDOW_START + k * 360f / ReelDeck.WINDOWS
            arcTo(Rect(c, outer), from, sweep, forceMoveTo = true)
            arcTo(Rect(c, inner), from + sweep, -sweep, forceMoveTo = false)
            close()
        }
    }
}

/** Empty-reel radii of tape a second: about one turn of the empty reel every two and a half seconds. */
private const val REEL_TAPE_SPEED = 2.5f
/** Where the first window starts at rest, in degrees clockwise from three o'clock: the upper left, as in a photo of a real reel. */
private const val WINDOW_START = 190f
private val TAPE = Color(0xFFB07A4E)
/** Smoked steel behind the tape in each window: dark enough to show the pack, softer than black. Matched by both share painters. */
private val REEL_WINDOW = Color(0xFF1E1F23)
