package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.settings.VinylAppearance

/**
 * Where the Open Reel deck sits in a player of [width] by [height]: its left and
 * top edges and its width (one deck width, [OpenReelDeck] measures in those).
 * Upright it takes the full width, up from a band kept free at the foot for the
 * song's title ([footer]); sideways it is [OpenReelDeck.HEIGHT] widths across,
 * beside a strip kept free on the right for the buttons ([sideStrip]). The reels
 * run off its edges on purpose.
 */
internal data class OpenReelFrame(val left: Float, val top: Float, val unit: Float, val sideways: Boolean)

internal fun openReelFrame(width: Float, height: Float, sideways: Boolean, footer: Float, sideStrip: Float): OpenReelFrame =
    if (sideways) {
        val unit = minOf(height, (width - sideStrip) / OpenReelDeck.HEIGHT).coerceAtLeast(1f)
        OpenReelFrame(((width - sideStrip) - unit * OpenReelDeck.HEIGHT) / 2f, (height - unit) / 2f, unit, true)
    } else {
        val unit = minOf(width, (height - footer) / OpenReelDeck.HEIGHT).coerceAtLeast(1f)
        OpenReelFrame((width - unit) / 2f, 0f, unit, false)
    }

/** The upright point ([x], [y]), in deck widths, on screen in [frame]. */
internal fun OpenReelFrame.at(x: Float, y: Float): Offset =
    if (sideways) {
        val p = OpenReelDeck.sideways(x, y)
        Offset(left + p[0] * unit, top + p[1] * unit)
    } else {
        Offset(left + x * unit, top + y * unit)
    }

/** Runs [block] with the canvas set so upright deck coordinates times [OpenReelFrame.unit] land where they belong. */
internal inline fun DrawScope.inOpenReelFrame(frame: OpenReelFrame, crossinline block: DrawScope.() -> Unit) {
    withTransform({
        translate(frame.left, frame.top)
        if (frame.sideways) {
            translate(OpenReelDeck.HEIGHT * frame.unit, 0f)
            rotate(90f, pivot = Offset.Zero)
        }
    }) { block() }
}

/**
 * The Open Reel skin's picture: the two reels with the cover printed on their
 * metal, each turning at the speed tape at its size would, the tape between
 * them past the rollers and the head, and the running light, lit while it
 * plays. Fills [modifier]; the title and buttons go over it. Dragging across it
 * scrubs, as on the other tape skins.
 */
@Composable
internal fun OpenReelStage(
    artwork: Any?,
    trackKey: String,
    style: VinylAppearance,
    palette: Color,
    spin: Boolean,
    progress: () -> Float,
    sideways: Boolean,
    onScrub: ((Float) -> Unit)?,
    onScrubFinished: () -> Unit,
    onScrubCanceled: () -> Unit,
    modifier: Modifier,
    footer: Dp = OPEN_REEL_FOOTER,
    sideStrip: Dp = OPEN_REEL_SIDE_STRIP,
) {
    val travel = rememberTapeTravel(spin, trackKey, OPEN_REEL_TAPE_SPEED)
    val tint = shellColour(style, palette)
    BoxWithConstraints(modifier) {
        val frame = openReelFrame(maxWidth.value, maxHeight.value, sideways, footer.value, sideStrip.value)
        val u = frame.unit
        Canvas(Modifier.fillMaxSize()) {
            val scale = density
            val f = OpenReelFrame(frame.left * scale, frame.top * scale, u * scale, sideways)
            inOpenReelFrame(f) { drawOpenReelBase(f.unit, progress().coerceIn(0f, 1f), running = spin, tint = tint) }
        }
        val coverSide = u * OpenReelDeck.REEL_R * OpenReelDeck.RIM * 2f
        for (upper in listOf(true, false)) {
            val c = if (upper) frame.at(OpenReelDeck.UPPER_X, OpenReelDeck.UPPER_Y) else frame.at(OpenReelDeck.LOWER_X, OpenReelDeck.LOWER_Y)
            val angle: () -> Float = { openReelAngle(travel.floatValue, progress().coerceIn(0f, 1f), upper) }
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset((c.x - coverSide / 2f).dp, (c.y - coverSide / 2f).dp)
                    .size(coverSide.dp)
                    .graphicsLayer { rotationZ = angle() }
                    .clip(CircleShape),
            )
        }
        // Reads no state, so it is drawn once rather than every frame the reels turn.
        Canvas(Modifier.fillMaxSize()) {
            val f = OpenReelFrame(frame.left * density, frame.top * density, u * density, sideways)
            inOpenReelFrame(f) { drawOpenReelMetal(f.unit, tint) }
        }
        Canvas(Modifier.fillMaxSize()) {
            val f = OpenReelFrame(frame.left * density, frame.top * density, u * density, sideways)
            val p = progress().coerceIn(0f, 1f)
            val t = travel.floatValue
            inOpenReelFrame(f) {
                drawOpenReelHub(Offset(OpenReelDeck.UPPER_X, OpenReelDeck.UPPER_Y) * f.unit, f.unit, openReelAngle(t, p, upper = true))
                drawOpenReelHub(Offset(OpenReelDeck.LOWER_X, OpenReelDeck.LOWER_Y) * f.unit, f.unit, openReelAngle(t, p, upper = false))
            }
        }
        CassetteScrubArea(progress, onScrub, onScrubFinished, onScrubCanceled) {}
    }
}

/** Each reel's turn: the upper one takes the tape up as the song goes on, the lower one gives it. */
internal fun openReelAngle(travel: Float, progress: Float, upper: Boolean): Float =
    OpenReelDeck.reelAngle(
        travel,
        progress,
        if (upper) OpenReelDeck.upperPack(progress) else OpenReelDeck.lowerPack(progress),
    )

/**
 * The whole deck in one go, for the share clip: upright, one deck width being
 * [unit] pixels, from the draw area's origin. The [cover] is cropped square and
 * printed on both reels; without one they are plain metal.
 */
fun DrawScope.drawOpenReelDeck(
    cover: ImageBitmap?,
    unit: Float,
    upperAngle: Float,
    lowerAngle: Float,
    progress: Float,
    running: Boolean,
    tint: Color,
) {
    drawOpenReelBase(unit, progress.coerceIn(0f, 1f), running, tint)
    val r = unit * OpenReelDeck.REEL_R * OpenReelDeck.RIM
    val upper = Offset(OpenReelDeck.UPPER_X, OpenReelDeck.UPPER_Y) * unit
    val lower = Offset(OpenReelDeck.LOWER_X, OpenReelDeck.LOWER_Y) * unit
    if (cover != null) {
        drawRoundCover(cover, upper, r, upperAngle)
        drawRoundCover(cover, lower, r, lowerAngle)
    }
    drawOpenReelMetal(unit, tint)
    drawOpenReelHub(upper, unit, upperAngle)
    drawOpenReelHub(lower, unit, lowerAngle)
}

/** [cover], cropped square, filling the circle of radius [r] at [c], turned by [angle]. */
internal fun DrawScope.drawRoundCover(cover: ImageBitmap, c: Offset, r: Float, angle: Float) {
    val side = minOf(cover.width, cover.height)
    clipPath(Path().apply { addOval(Rect(c, r)) }) {
        rotate(angle, pivot = c) {
            drawImage(
                cover,
                srcOffset = IntOffset((cover.width - side) / 2, (cover.height - side) / 2),
                srcSize = IntSize(side, side),
                dstOffset = IntOffset((c.x - r).toInt(), (c.y - r).toInt()),
                dstSize = IntSize((r * 2f).toInt(), (r * 2f).toInt()),
            )
        }
    }
}

/**
 * Under the covers, upright with one deck width [u] pixels: the reels' shadows,
 * the tape (moving with the packs at [progress]), the rollers, the head, the
 * running light (lit while [running]) and plain metal where each cover goes,
 * so a cover still loading leaves no hole.
 */
private fun DrawScope.drawOpenReelBase(u: Float, progress: Float, running: Boolean, tint: Color) {
    val reel = u * OpenReelDeck.REEL_R
    val reels = listOf(Offset(OpenReelDeck.UPPER_X, OpenReelDeck.UPPER_Y) * u, Offset(OpenReelDeck.LOWER_X, OpenReelDeck.LOWER_Y) * u)
    for (c in reels) {
        drawCircle(Color.Black.copy(alpha = 0.22f), radius = reel * 1.05f, center = c + Offset(u * 0.012f, u * 0.026f))
        drawCircle(Color.Black.copy(alpha = 0.34f), radius = reel * 1.01f, center = c + Offset(u * 0.004f, u * 0.010f))
    }
    val points = OpenReelDeck.tapePath(OpenReelDeck.lowerPack(progress), OpenReelDeck.upperPack(progress))
    val tape = Path().apply {
        moveTo(points[0] * u, points[1] * u)
        for (i in 2 until points.size step 2) lineTo(points[i] * u, points[i + 1] * u)
    }
    drawPath(tape, OPEN_REEL_TAPE, style = Stroke(u * 0.0075f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(tape, Color.White.copy(alpha = 0.30f), style = Stroke(u * 0.0018f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

    val tilt = OpenReelDeck.headTilt()
    val head = OpenReelDeck.head()
    drawHead(Offset(head[0], head[1]) * u, tilt, w = u, hw = u * OpenReelDeck.HEAD_W, hh = u * OpenReelDeck.HEAD_H)
    val light = OpenReelDeck.light()
    drawRunningLight(Offset(light[0], light[1]) * u, tilt, running, w = u * 1.25f)
    val rollers = OpenReelDeck.ROLLERS
    for (i in rollers.indices step 2) drawRoller(Offset(rollers[i], rollers[i + 1]) * u, u * OpenReelDeck.ROLLER_R)

    val metal = lerp(Color(Steel.T4), tint, 0.18f)
    for (c in reels) drawCircle(metal, radius = reel * OpenReelDeck.RIM, center = c)
}

/**
 * The metal over both covers: a sheen that stays put whatever the reels do, as
 * light would, fine turned rings, which look the same at any angle, and the rim
 * with a touch of [tint] at its edge.
 */
private fun DrawScope.drawOpenReelMetal(u: Float, tint: Color) {
    val reel = u * OpenReelDeck.REEL_R
    val face = reel * OpenReelDeck.RIM
    for (c in listOf(Offset(OpenReelDeck.UPPER_X, OpenReelDeck.UPPER_Y) * u, Offset(OpenReelDeck.LOWER_X, OpenReelDeck.LOWER_Y) * u)) {
        drawCircle(
            Brush.sweepGradient(
                listOf(
                    Color(Steel.T1).copy(alpha = 0.40f),
                    Color(Steel.T6).copy(alpha = 0.22f),
                    Color(Steel.T1).copy(alpha = 0.34f),
                    Color(Steel.T9).copy(alpha = 0.30f),
                    Color(Steel.T1).copy(alpha = 0.40f),
                ),
                center = c,
            ),
            radius = face,
            center = c,
        )
        var ring = reel * OpenReelDeck.HUB * 1.4f
        var n = 0
        while (ring < face) {
            drawCircle(
                if (n % 2 == 0) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.09f),
                radius = ring,
                center = c,
                style = Stroke(u * 0.0016f),
            )
            ring += reel * 0.011f
            n++
        }
        val rimW = reel * (1f - OpenReelDeck.RIM)
        drawCircle(
            Brush.linearGradient(
                listOf(Color(Steel.T0), lerp(Color(Steel.T4), tint, 0.35f), Color(Steel.T1), lerp(Color(Steel.T6), tint, 0.45f)),
                start = c - Offset(reel, reel),
                end = c + Offset(reel, reel),
            ),
            radius = reel - rimW / 2f,
            center = c,
            style = Stroke(rimW),
        )
        drawCircle(Color.Black.copy(alpha = 0.38f), radius = face, center = c, style = Stroke(u * 0.0020f))
        drawCircle(Color.White.copy(alpha = 0.55f), radius = reel - u * 0.001f, center = c, style = Stroke(u * 0.0020f))
    }
}

/** A reel's chrome hub at [c], its three spokes turned by [angle]. */
private fun DrawScope.drawOpenReelHub(c: Offset, u: Float, angle: Float) {
    val hub = u * OpenReelDeck.REEL_R * OpenReelDeck.HUB
    drawCircle(Color.Black.copy(alpha = 0.38f), radius = hub * 1.18f, center = c + Offset(hub * 0.10f, hub * 0.22f))
    drawCircle(
        Brush.radialGradient(listOf(Color(Steel.T0), Color(Steel.T4), Color(Steel.T7)), center = c - Offset(hub * 0.3f, hub * 0.3f), radius = hub * 1.5f),
        radius = hub,
        center = c,
    )
    rotate(angle, pivot = c) {
        for (k in 0 until 3) {
            rotate(k * 120f, pivot = c) {
                drawLine(Color(0xFF1C1C20), c, c - Offset(0f, hub * 0.80f), strokeWidth = hub * 0.30f, cap = StrokeCap.Round)
            }
        }
    }
    drawCircle(Color(0xFF111113), radius = hub * 0.22f, center = c)
    drawCircle(Color.Black.copy(alpha = 0.50f), radius = hub, center = c, style = Stroke(hub * 0.10f))
}

/** Room kept at the foot of the upright player for the title, and on the right of the sideways one for the buttons. */
internal val OPEN_REEL_FOOTER = 96.dp
internal val OPEN_REEL_SIDE_STRIP = 72.dp

/** Empty-reel radii of tape a second: the emptier reel turns about once every two seconds. */
private const val OPEN_REEL_TAPE_SPEED = 3.0f
private val OPEN_REEL_TAPE = Color(0xFF9C6B43)
