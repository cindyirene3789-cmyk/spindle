package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylColorMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The cassette version of the vinyl layout: a tape with the cover as its label
 * and two reels that turn while the song plays. Tape runs off the left reel onto
 * the right as the song goes on ([progress]), and each reel turns at the speed
 * tape at its size would, so the near-empty one spins fastest, as on a real deck.
 * Dragging across it scrubs, standing in for the record's tonearm.
 */
@Composable
internal fun CassetteTape(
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
    fullScreen: Boolean = false,
) {
    val travel = rememberTapeTravel(spin, trackKey, TAPE_SPEED)
    val shell = shellColour(style, palette)
    BoxWithConstraints(modifier) {
        val frame = tapeFrame(
            maxWidth.value, maxHeight.value, LocalDensity.current.density, CassetteFace.ASPECT,
            mountTopInset, maxDiscBottom, landscape, wholeDisc, fullScreen,
        )
        val w = frame.width
        val h = w / CassetteFace.ASPECT
        Box(Modifier.offset(frame.left.dp, frame.top.dp).size(w.dp, h.dp)) {
            Canvas(Modifier.fillMaxSize()) { drawShell(shell) }
            // The cover filling the label.
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset((w * CassetteFace.LABEL_LEFT).dp, (h * CassetteFace.LABEL_TOP).dp)
                    .size(
                        (w * (CassetteFace.LABEL_RIGHT - CassetteFace.LABEL_LEFT)).dp,
                        (h * (CassetteFace.LABEL_BOTTOM - CassetteFace.LABEL_TOP)).dp,
                    )
                    .clip(RoundedCornerShape((w * CassetteFace.LABEL_CORNER).dp))
                    .graphicsLayer { alpha = coverAlpha() }
                    .then(
                        if (labelPlacement != null) {
                            Modifier.onGloballyPositioned { labelPlacement(it) { 0f } }
                        } else {
                            Modifier
                        },
                    ),
            )
            Canvas(Modifier.fillMaxSize()) {
                drawWindow(progress().coerceIn(0f, 1f), travel.floatValue)
            }
        }
    }
}

/** Where a tape deck sits in the player, in dp: its left and top edges and its width. */
internal class TapeFrame(val left: Float, val top: Float, val width: Float)

/**
 * Fits a deck [aspect] times wider than tall into its own stage, centred with an
 * even margin on every side. A record may run off the edge because a cropped
 * circle reads as a choice; a cut-off rectangle reads as a mistake, so a deck
 * never touches an edge. In portrait the stage runs from below the drag handle
 * to [maxDiscBottom] (the top of the song's title, in px); elsewhere it is the
 * whole box. [fullScreen] gives it the whole box with no margin.
 */
internal fun tapeFrame(
    boxW: Float,
    boxH: Float,
    density: Float,
    aspect: Float,
    mountTopInset: Int,
    maxDiscBottom: Float?,
    landscape: Boolean,
    wholeDisc: Boolean,
    fullScreen: Boolean,
): TapeFrame {
    if (fullScreen) {
        val w = min(boxW * 0.98f, boxH * aspect * 0.98f)
        return TapeFrame((boxW - w) / 2f, (boxH - w / aspect) / 2f, w)
    }
    val margin = (boxW * DECK_MARGIN_SHARE).coerceIn(DECK_MARGIN_MIN, DECK_MARGIN_MAX)
    val portraitStage = !landscape && !wholeDisc
    val stageTop = if (portraitStage) mountTopInset / density + DECK_HANDLE_CLEARANCE else margin
    val stageBottom = when {
        !portraitStage -> boxH - margin
        maxDiscBottom != null && maxDiscBottom > 0f -> min(maxDiscBottom / density, boxH)
        else -> boxH * DECK_PORTRAIT_STAGE_SHARE
    }
    val roomH = (stageBottom - stageTop).coerceAtLeast(1f)
    val w = min(boxW - 2f * margin, roomH * aspect).coerceAtLeast(1f)
    val h = w / aspect
    return TapeFrame((boxW - w) / 2f, stageTop + (roomH - h) / 2f, w)
}

/** Side margin of a deck: a share of the stage width, kept between the phone and desktop margins (dp). */
private const val DECK_MARGIN_SHARE = 0.06f
private const val DECK_MARGIN_MIN = 24f
private const val DECK_MARGIN_MAX = 48f
/** Room left for the player's drag handle above a portrait deck (dp). */
private const val DECK_HANDLE_CLEARANCE = 44f
/** Portrait stage height before the title has been measured. */
private const val DECK_PORTRAIT_STAGE_SHARE = 0.55f

/**
 * Tape travelled, in units the deck's own drawing turns into reel angles:
 * advances while [spin], kept per song, and only redraws what reads it.
 */
@Composable
internal fun rememberTapeTravel(spin: Boolean, trackKey: String, speed: Float): MutableFloatState {
    val travel = remember(trackKey) { mutableFloatStateOf(0f) }
    LaunchedEffect(spin, trackKey) {
        if (!spin) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) travel.floatValue += (now - last) / 1_000_000_000f * speed
                last = now
            }
        }
    }
    return travel
}

/** A horizontal drag across the cassette moves through the song, like the tonearm on a record. */
/**
 * The whole player area as the cassette's drag-to-seek surface. Its own function so
 * the player's large composable stays inside its DEX register budget.
 */
@Composable
internal fun CassetteScrubArea(
    progress: () -> Float,
    onScrub: ((Float) -> Unit)?,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onSeeking: (Boolean) -> Unit,
) {
    Box(Modifier.fillMaxSize().cassetteScrub(progress, onScrub, onFinish, onCancel, onSeeking))
}

@Composable
internal fun Modifier.cassetteScrub(
    progress: () -> Float,
    onScrub: ((Float) -> Unit)?,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onSeeking: (Boolean) -> Unit,
): Modifier {
    if (onScrub == null) return this
    // Latest callbacks without restarting the gesture: a restart mid-drag cancels it.
    val currentProgress by rememberUpdatedState(progress)
    val currentScrub by rememberUpdatedState(onScrub)
    val finish by rememberUpdatedState(onFinish)
    val cancel by rememberUpdatedState(onCancel)
    val seeking by rememberUpdatedState(onSeeking)
    return pointerInput(Unit) {
        var start = 0f
        var moved = 0f
        detectHorizontalDragGestures(
            onDragStart = {
                start = currentProgress()
                moved = 0f
                seeking(true)
            },
            onDragEnd = {
                finish()
                seeking(false)
            },
            onDragCancel = {
                cancel()
                seeking(false)
            },
        ) { change, dx ->
            change.consume()
            moved += dx
            currentScrub((start + moved / size.width).coerceIn(0f, 1f))
        }
    }
}

internal fun shellColour(style: VinylAppearance, palette: Color): Color = when (style.colorMode) {
    VinylColorMode.BLACK -> Color(0xFF2A2A2E)
    VinylColorMode.ALBUM -> lerp(palette, Color.Black, 0.35f)
    VinylColorMode.CUSTOM -> Color(style.customColor)
}

/** Smoky plastic with a metal edge, an inner frame, corner screws and the strip at the foot. */
private fun DrawScope.drawShell(shell: Color) {
    val w = size.width
    val h = size.height
    val r = CornerRadius(w * CassetteFace.CORNER)
    drawRoundRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset(0f, h * 0.015f), size = size, cornerRadius = r)
    val body = Size(w, h * 0.985f)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(lerp(shell, Color.White, 0.12f), shell, lerp(shell, Color.Black, 0.30f)),
            endY = body.height,
        ),
        size = body,
        cornerRadius = r,
    )
    // The metal edge, drawn just inside the outline so a tape flush with the screen's edge keeps all of it.
    val rim = w * CassetteFace.RIM
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.60f), Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.38f)),
            endY = body.height,
        ),
        topLeft = Offset(rim / 2f, rim / 2f),
        size = Size(w - rim, body.height - rim),
        cornerRadius = CornerRadius(r.x - rim / 2f),
        style = Stroke(width = rim),
    )
    val inset = w * CassetteFace.FRAME_INSET
    val frame = Size(w - inset * 2f, body.height - inset * 2f)
    val frameCorner = CornerRadius(w * CassetteFace.CORNER * 0.6f)
    drawRoundRect(Color.Black.copy(alpha = 0.40f), Offset(inset, inset), frame, frameCorner, style = Stroke(w * 0.004f))
    drawRoundRect(
        Color.White.copy(alpha = 0.10f),
        Offset(inset + w * 0.004f, inset + w * 0.004f),
        Size(frame.width - w * 0.008f, frame.height - w * 0.008f),
        frameCorner,
        style = Stroke(w * 0.003f),
    )
    val strip = Path().apply {
        moveTo(w * CassetteFace.STRIP_BOTTOM_LEFT, body.height)
        lineTo(w * CassetteFace.STRIP_TOP_LEFT, h * CassetteFace.STRIP_TOP)
        lineTo(w * CassetteFace.STRIP_TOP_RIGHT, h * CassetteFace.STRIP_TOP)
        lineTo(w * CassetteFace.STRIP_BOTTOM_RIGHT, body.height)
        close()
    }
    drawPath(strip, lerp(shell, Color.Black, 0.32f))
    drawPath(strip, Color.White.copy(alpha = 0.16f), style = Stroke(w * 0.003f))
    val holesY = h * CassetteFace.HOLES_Y
    for (x in CassetteFace.ROUND_HOLES_X) {
        val c = Offset(w * x, holesY)
        drawCircle(Color(0xFF0B0B0C), radius = w * CassetteFace.ROUND_HOLE_R, center = c)
        drawCircle(Color.White.copy(alpha = 0.20f), radius = w * CassetteFace.ROUND_HOLE_R, center = c, style = Stroke(w * 0.003f))
    }
    val side = w * CassetteFace.SQUARE_HOLE
    for (x in CassetteFace.SQUARE_HOLES_X) {
        val tl = Offset(w * x - side / 2f, holesY - side / 2f)
        drawRoundRect(Color(0xFF0B0B0C), tl, Size(side, side), CornerRadius(side * 0.2f))
        drawRoundRect(Color.White.copy(alpha = 0.20f), tl, Size(side, side), CornerRadius(side * 0.2f), style = Stroke(w * 0.003f))
    }
    drawScrew(Offset(w * 0.5f, h * CassetteFace.BOTTOM_SCREW_Y), w * CassetteFace.BOTTOM_SCREW_R)
    val screws = CassetteFace.SCREWS
    for (i in screws.indices step 2) drawScrew(Offset(w * screws[i], h * screws[i + 1]), w * CassetteFace.SCREW_R)
}

/** A cross-head screw. Shared with the reel-to-reel deck. */
internal fun DrawScope.drawScrew(c: Offset, r: Float) {
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFEDEDF0), Color(0xFF85858B)), center = c - Offset(r * 0.35f, r * 0.35f), radius = r * 1.5f),
        radius = r,
        center = c,
    )
    drawCircle(Color.Black.copy(alpha = 0.55f), radius = r, center = c, style = Stroke(r * 0.18f))
    val arm = r * 0.55f
    val slot = Color(0xFF34343A)
    drawLine(slot, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = r * 0.22f)
    drawLine(slot, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = r * 0.22f)
}

private fun DrawScope.drawWindow(progress: Float, travel: Float) {
    val w = size.width
    val h = size.height
    // A thin dark edge round the label.
    drawRoundRect(
        Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(w * CassetteFace.LABEL_LEFT, h * CassetteFace.LABEL_TOP),
        size = Size(w * (CassetteFace.LABEL_RIGHT - CassetteFace.LABEL_LEFT), h * (CassetteFace.LABEL_BOTTOM - CassetteFace.LABEL_TOP)),
        cornerRadius = CornerRadius(w * CassetteFace.LABEL_CORNER),
        style = Stroke(w * 0.004f),
    )
    val winLeft = w * CassetteFace.WINDOW_LEFT
    val winTop = h * CassetteFace.WINDOW_TOP
    val winW = w * (CassetteFace.WINDOW_RIGHT - CassetteFace.WINDOW_LEFT)
    val winH = h * (CassetteFace.WINDOW_BOTTOM - CassetteFace.WINDOW_TOP)
    val corner = CornerRadius(winH * 0.5f)
    drawRoundRect(Color(0xF20E0E10), topLeft = Offset(winLeft, winTop), size = Size(winW, winH), cornerRadius = corner)
    val cy = winTop + winH / 2f
    val hub = winH * CassetteFace.HUB
    val full = winH * CassetteFace.FULL_PACK
    val leftC = Offset(w * CassetteFace.LEFT_REEL_X, cy)
    val rightC = Offset(w * CassetteFace.RIGHT_REEL_X, cy)
    val leftR = winH * CassetteFace.leftPack(progress)
    val rightR = winH * CassetteFace.rightPack(progress)
    val window = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(winLeft, winTop, winLeft + winW, winTop + winH, corner))
    }
    clipPath(window) {
        for ((c, r) in listOf(leftC to leftR, rightC to rightR)) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF6E4A33), Color(0xFF3A2416)), center = c, radius = r.coerceAtLeast(1f)),
                radius = r,
                center = c,
            )
            drawCircle(Color.White.copy(alpha = 0.30f), radius = full, center = c, style = Stroke(winH * 0.025f))
        }
        // The strand running across between the two packs.
        drawLine(Color(0xFF5A3A26), Offset(leftC.x, cy + leftR), Offset(rightC.x, cy + rightR), strokeWidth = winH * 0.03f)
    }
    drawRoundRect(
        Color.White.copy(alpha = 0.26f),
        topLeft = Offset(winLeft, winTop),
        size = Size(winW, winH),
        cornerRadius = corner,
        style = Stroke(w * 0.004f),
    )
    // Same tape speed on both reels, so each turns at speed over its own radius.
    drawCassetteHub(leftC, hub, travel * hub / leftR * DEGREES_PER_RADIAN + progress * 1440f)
    drawCassetteHub(rightC, hub, travel * hub / rightR * DEGREES_PER_RADIAN + progress * 1440f)
    drawLine(
        Color.White.copy(alpha = 0.12f),
        Offset(winLeft + winW * 0.08f, winTop + winH * 0.22f),
        Offset(winLeft + winW * 0.30f, winTop + winH * 0.22f),
        strokeWidth = winH * 0.05f,
    )
    drawTrack(progress)
}

/** A silver-rimmed dark hub with six white teeth, turned to [angle] degrees. */
private fun DrawScope.drawCassetteHub(center: Offset, hub: Float, angle: Float) {
    drawCircle(Color(0xFFCFCFD4), radius = hub, center = center)
    drawCircle(Color(0xFF17171A), radius = hub * 0.80f, center = center)
    rotate(angle, pivot = center) {
        for (i in 0 until 6) {
            val a = i * PI.toFloat() / 3f
            drawLine(
                Color(0xFFF4F4F6),
                Offset(center.x + cos(a) * hub * 0.42f, center.y + sin(a) * hub * 0.42f),
                Offset(center.x + cos(a) * hub * 0.72f, center.y + sin(a) * hub * 0.72f),
                strokeWidth = hub * 0.16f,
                cap = StrokeCap.Round,
            )
        }
    }
    drawCircle(Color(0xFFBFC0C4), radius = hub * 0.26f, center = center)
    drawCircle(Color(0xFF2A2A2E), radius = hub * 0.11f, center = center)
}

/** The dotted track under the label, its dot at [progress] through the song. */
private fun DrawScope.drawTrack(progress: Float) {
    val w = size.width
    val h = size.height
    val y = h * CassetteFace.TRACK_Y
    val x0 = w * CassetteFace.TRACK_LEFT
    val x1 = w * CassetteFace.TRACK_RIGHT
    drawLine(Color.White.copy(alpha = 0.22f), Offset(x0, y), Offset(x1, y), strokeWidth = w * 0.0035f)
    val tick = h * 0.012f
    for (i in 0..CassetteFace.TRACK_TICKS) {
        val x = x0 + (x1 - x0) * i / CassetteFace.TRACK_TICKS
        drawLine(Color.White.copy(alpha = 0.18f), Offset(x, y - tick), Offset(x, y + tick), strokeWidth = w * 0.002f)
    }
    val dot = Offset(x0 + (x1 - x0) * progress, y)
    drawCircle(Color.White.copy(alpha = 0.22f), radius = w * CassetteFace.TRACK_DOT_R * 2f, center = dot)
    drawCircle(Color.White, radius = w * CassetteFace.TRACK_DOT_R, center = dot)
}

/** Hub radii of tape a second: about one turn of an empty reel every two seconds. */
private const val TAPE_SPEED = 3.2f
internal const val DEGREES_PER_RADIAN = 57.29578f
