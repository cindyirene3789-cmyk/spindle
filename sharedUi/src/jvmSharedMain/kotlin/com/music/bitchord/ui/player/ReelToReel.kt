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

/**
 * The reel-to-reel version of the vinyl layout: two clear reels over a deck
 * plate, the cover turning at the centre of each, the tape threaded between
 * them past the guide rollers and the head. Tape runs off the left reel onto
 * the right as the song goes on ([progress]), each reel turning at the speed
 * tape at its size would. Dragging across it scrubs, as on the cassette.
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
                drawReelBack(ReelDeck.LEFT_X, ReelDeck.leftPack(p), reelAngle(travel, p, ReelDeck.leftPack(p)), tint)
                drawReelBack(ReelDeck.RIGHT_X, ReelDeck.rightPack(p), reelAngle(travel, p, ReelDeck.rightPack(p)), tint)
            }
            val labelSide = w * ReelDeck.REEL_R * ReelDeck.LABEL * 2f
            for (left in listOf(true, false)) {
                val angle: () -> Float = {
                    val p = progress().coerceIn(0f, 1f)
                    reelAngle(travel, p, if (left) ReelDeck.leftPack(p) else ReelDeck.rightPack(p))
                }
                val cx = w * if (left) ReelDeck.LEFT_X else ReelDeck.RIGHT_X
                AsyncImage(
                    model = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .offset((cx - labelSide / 2f).dp, (w * ReelDeck.REELS_Y - labelSide / 2f).dp)
                        .size(labelSide.dp)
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
            Canvas(Modifier.fillMaxSize()) {
                val p = progress().coerceIn(0f, 1f)
                drawReelFront(ReelDeck.LEFT_X)
                drawReelFront(ReelDeck.RIGHT_X)
                drawDeck(ReelDeck.leftPack(p), ReelDeck.rightPack(p))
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

/** The clear flange, the tape pack with its grooves, and the three lighter spokes over it. */
private fun DrawScope.drawReelBack(xShare: Float, pack: Float, angle: Float, tint: Color) {
    val w = size.width
    val c = Offset(w * xShare, w * ReelDeck.REELS_Y)
    val reel = w * ReelDeck.REEL_R
    val plastic = lerp(tint, Color.White, 0.45f)
    drawCircle(plastic.copy(alpha = 0.10f), radius = reel, center = c)
    val packR = reel * pack
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF7A5238), Color(0xFF4A2F1E), Color(0xFF2E1C11)), center = c, radius = packR),
        radius = packR,
        center = c,
    )
    var groove = reel * ReelDeck.LABEL_RING + reel * 0.035f
    while (groove < packR) {
        drawCircle(Color.Black.copy(alpha = 0.12f), radius = groove, center = c, style = Stroke(w * 0.0012f))
        groove += reel * 0.035f
    }
    drawCircle(Color.White.copy(alpha = 0.10f), radius = packR, center = c, style = Stroke(w * 0.0015f))
    rotate(angle, pivot = c) {
        for (i in 0 until ReelDeck.SPOKES) {
            val spoke = spokePath(c, reel, i * 360f / ReelDeck.SPOKES)
            drawPath(spoke, plastic.copy(alpha = 0.16f))
            drawPath(spoke, Color.White.copy(alpha = 0.22f), style = Stroke(w * 0.002f))
        }
    }
    drawCircle(Color.White.copy(alpha = 0.45f), radius = reel, center = c, style = Stroke(w * 0.004f))
    drawCircle(Color.White.copy(alpha = 0.14f), radius = reel * 0.965f, center = c, style = Stroke(w * 0.002f))
}

/** One spoke: a band of the reel between its inner and outer radius, centred on [startDeg]. */
private fun spokePath(c: Offset, reel: Float, startDeg: Float): Path {
    val outer = reel * ReelDeck.SPOKE_OUTER
    val inner = reel * ReelDeck.SPOKE_INNER
    val from = startDeg - ReelDeck.SPOKE_SWEEP / 2f
    return Path().apply {
        arcTo(Rect(c, outer), from, ReelDeck.SPOKE_SWEEP, forceMoveTo = true)
        arcTo(Rect(c, inner), from + ReelDeck.SPOKE_SWEEP, -ReelDeck.SPOKE_SWEEP, forceMoveTo = false)
        close()
    }
}

/** The dark ring round the cover and the silver cap on the spindle. */
private fun DrawScope.drawReelFront(xShare: Float) {
    val w = size.width
    val c = Offset(w * xShare, w * ReelDeck.REELS_Y)
    val reel = w * ReelDeck.REEL_R
    val ringW = reel * (ReelDeck.LABEL_RING - ReelDeck.LABEL)
    drawCircle(Color(0xFF151517), radius = reel * ReelDeck.LABEL + ringW / 2f, center = c, style = Stroke(ringW))
    drawCircle(Color.White.copy(alpha = 0.18f), radius = reel * ReelDeck.LABEL_RING, center = c, style = Stroke(w * 0.0015f))
    val cap = reel * ReelDeck.CAP
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFF4F4F6), Color(0xFF9C9CA2), Color(0xFF6A6A70)), center = c - Offset(cap * 0.3f, cap * 0.3f), radius = cap * 1.4f),
        radius = cap,
        center = c,
    )
    drawCircle(Color.Black.copy(alpha = 0.45f), radius = cap, center = c, style = Stroke(cap * 0.12f))
}

/** The deck plate with its screws, the head, the tape threaded past the rollers. */
private fun DrawScope.drawDeck(leftPack: Float, rightPack: Float) {
    val w = size.width
    val plateTl = Offset(w * ReelDeck.PLATE_LEFT, w * ReelDeck.PLATE_TOP)
    val plate = Size(w * (ReelDeck.PLATE_RIGHT - ReelDeck.PLATE_LEFT), w * (ReelDeck.PLATE_BOTTOM - ReelDeck.PLATE_TOP))
    val corner = CornerRadius(w * ReelDeck.PLATE_CORNER)
    drawRoundRect(Color.Black.copy(alpha = 0.45f), plateTl + Offset(0f, w * 0.006f), plate, corner)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF3C3D42), Color(0xFF26272B), Color(0xFF1B1C1F)), startY = plateTl.y, endY = plateTl.y + plate.height),
        plateTl,
        plate,
        corner,
    )
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.12f)), startY = plateTl.y, endY = plateTl.y + plate.height),
        plateTl,
        plate,
        corner,
        style = Stroke(w * 0.004f),
    )
    val bevel = w * 0.008f
    drawRoundRect(
        Color.Black.copy(alpha = 0.35f),
        plateTl + Offset(bevel, bevel),
        Size(plate.width - bevel * 2f, plate.height - bevel * 2f),
        CornerRadius(w * ReelDeck.PLATE_CORNER * 0.6f),
        style = Stroke(w * 0.002f),
    )
    val screws = ReelDeck.PLATE_SCREWS
    for (i in screws.indices step 2) drawScrew(Offset(w * screws[i], w * screws[i + 1]), w * ReelDeck.PLATE_SCREW_R)

    // The head: a silver block on a dark base.
    val headC = Offset(w * ReelDeck.HEAD_X, w * ReelDeck.HEAD_Y)
    val headW = w * ReelDeck.HEAD_W
    val headH = w * ReelDeck.HEAD_H
    drawRoundRect(Color(0xFF151518), headC - Offset(headW * 0.62f, headH * 0.58f), Size(headW * 1.24f, headH * 1.16f), CornerRadius(headW * 0.14f))
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFF0F0F3), Color(0xFFA8A8AE), Color(0xFF7C7C82)), startY = headC.y - headH / 2f, endY = headC.y + headH / 2f),
        headC - Offset(headW / 2f, headH / 2f),
        Size(headW, headH),
        CornerRadius(headW * 0.12f),
    )
    drawRoundRect(
        Color.Black.copy(alpha = 0.28f),
        headC - Offset(headW * 0.30f, headH * 0.22f),
        Size(headW * 0.60f, headH * 0.44f),
        CornerRadius(headW * 0.06f),
        style = Stroke(w * 0.002f),
    )

    // The tape, off the left pack, round the rollers and onto the right.
    val points = ReelDeck.tapePath(leftPack, rightPack)
    val tape = Path().apply {
        moveTo(w * points[0], w * points[1])
        for (i in 2 until points.size step 2) lineTo(w * points[i], w * points[i + 1])
    }
    drawPath(tape, Color(0xFF8A5A3A), style = Stroke(w * 0.006f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(tape, Color.White.copy(alpha = 0.18f), style = Stroke(w * 0.0015f, cap = StrokeCap.Round, join = StrokeJoin.Round))

    val rollers = ReelDeck.ROLLERS
    val rr = w * ReelDeck.ROLLER_R
    for (i in rollers.indices step 2) {
        val c = Offset(w * rollers[i], w * rollers[i + 1])
        drawCircle(Color(0xFF0E0E10), radius = rr * 1.3f, center = c)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFF2F2F4), Color(0xFF9A9AA0)), center = c - Offset(rr * 0.3f, rr * 0.3f), radius = rr * 1.4f),
            radius = rr,
            center = c,
        )
        drawCircle(Color(0xFF3A3A40), radius = rr * 0.28f, center = c)
    }
}

/** Empty-reel radii of tape a second: about one turn of the empty reel every two and a half seconds. */
private const val REEL_TAPE_SPEED = 2.5f
