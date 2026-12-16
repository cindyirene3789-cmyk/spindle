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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
    // Tape travelled, in reel-hub radii: advances while playing, kept per song.
    var travel by remember(trackKey) { mutableFloatStateOf(0f) }
    LaunchedEffect(spin, trackKey) {
        if (!spin) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) travel += (now - last) / 1_000_000_000f * TAPE_SPEED
                last = now
            }
        }
    }
    val shell = shellColour(style, palette)
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current.density
        val boxW = maxWidth.value
        val boxH = maxHeight.value
        // The room the record would take, so the tape sits where the record
        // does and stays clear of the controls the layout puts beside it.
        val g = RecordGeometry(Size(boxW * density, boxH * density), mountTopInset, maxDiscBottom, landscape, wholeDisc)
        val roomTop = if (landscape || wholeDisc) (g.center.y - g.radius) / density else mountTopInset / density
        val roomBottom = (g.center.y + g.radius) / density
        val roomH = (roomBottom - roomTop).coerceAtLeast(1f)
        val centreX = if (landscape || wholeDisc) g.center.x / density else boxW / 2f
        // 100 by 63.8 mm, a real compact cassette's face.
        val w = if (fullScreen) {
            min(boxW * 0.98f, boxH * ASPECT * 0.98f)
        } else {
            min(min(boxW * 0.92f, roomH * ASPECT * 0.92f), if (landscape || wholeDisc) g.radius * 2.2f / density else boxW)
        }
        val h = w / ASPECT
        val left = if (fullScreen) (boxW - w) / 2f else (centreX - w / 2f).coerceIn(0f, (boxW - w).coerceAtLeast(0f))
        val top = if (fullScreen) (boxH - h) / 2f else roomTop + (roomH - h) / 2f
        Box(Modifier.offset(left.dp, top.dp).size(w.dp, h.dp)) {
            Canvas(Modifier.fillMaxSize()) { drawShell(shell) }
            // The label across the top two thirds, the cover filling it.
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset((w * 0.07f).dp, (h * 0.08f).dp)
                    .size((w * 0.86f).dp, (h * 0.56f).dp)
                    .clip(RoundedCornerShape((w * 0.02f).dp))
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
                drawWindow(progress().coerceIn(0f, 1f), travel)
            }
        }
    }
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

private fun shellColour(style: VinylAppearance, palette: Color): Color = when (style.colorMode) {
    VinylColorMode.BLACK -> Color(0xFF2A2A2E)
    VinylColorMode.ALBUM -> lerp(palette, Color.Black, 0.35f)
    VinylColorMode.CUSTOM -> Color(style.customColor)
}

private fun DrawScope.drawShell(shell: Color) {
    val w = size.width
    val h = size.height
    val r = CornerRadius(w * 0.04f)
    drawRoundRect(lerp(shell, Color.Black, 0.45f), topLeft = Offset(0f, h * 0.012f), size = size, cornerRadius = r)
    drawRoundRect(shell, size = Size(w, h * 0.985f), cornerRadius = r)
    drawRoundRect(
        Color.White.copy(alpha = 0.10f),
        size = Size(w, h * 0.985f),
        cornerRadius = r,
        style = Stroke(width = w * 0.006f),
    )
    // The raised strip at the bottom where the tape meets the heads.
    val strip = Path().apply {
        moveTo(w * 0.20f, h * 0.985f)
        lineTo(w * 0.25f, h * 0.76f)
        lineTo(w * 0.75f, h * 0.76f)
        lineTo(w * 0.80f, h * 0.985f)
        close()
    }
    drawPath(strip, lerp(shell, Color.Black, 0.22f))
    for (x in listOf(0.34f, 0.5f, 0.66f)) {
        drawCircle(Color.Black.copy(alpha = 0.55f), radius = w * 0.016f, center = Offset(w * x, h * 0.885f))
    }
    for ((x, y) in listOf(0.035f to 0.05f, 0.965f to 0.05f, 0.035f to 0.93f, 0.965f to 0.93f, 0.5f to 0.04f)) {
        drawCircle(Color.Black.copy(alpha = 0.35f), radius = w * 0.011f, center = Offset(w * x, h * y))
        drawCircle(Color.White.copy(alpha = 0.18f), radius = w * 0.004f, center = Offset(w * x, h * y))
    }
}

private fun DrawScope.drawWindow(progress: Float, travel: Float) {
    val w = size.width
    val h = size.height
    // The clear window across the middle of the label, where the reels show.
    val winTop = h * 0.30f
    val winH = h * 0.24f
    val winLeft = w * 0.24f
    val winW = w * 0.52f
    drawRoundRect(
        Color(0xE6141416),
        topLeft = Offset(winLeft, winTop),
        size = Size(winW, winH),
        cornerRadius = CornerRadius(winH * 0.5f),
    )
    val cy = winTop + winH / 2f
    val hub = winH * 0.2f
    // The fullest pack is just under half the window's height, so it stays inside.
    val full = winH * 0.47f
    val leftC = Offset(w * 0.355f, cy)
    val rightC = Offset(w * 0.645f, cy)
    val leftR = hub + (full - hub) * (1f - progress)
    val rightR = hub + (full - hub) * progress
    val tape = Color(0xFF4A2E1E)
    val window = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                winLeft, winTop, winLeft + winW, winTop + winH, CornerRadius(winH * 0.5f),
            ),
        )
    }
    clipPath(window) {
        drawCircle(tape, radius = leftR, center = leftC)
        drawCircle(tape, radius = rightR, center = rightC)
    }
    // Same tape speed on both reels, so each turns at speed over its own radius.
    val leftAngle = travel * hub / leftR * DEGREES_PER_RADIAN
    val rightAngle = travel * hub / rightR * DEGREES_PER_RADIAN
    drawReel(leftC, hub, leftAngle + progress * 1440f)
    drawReel(rightC, hub, rightAngle + progress * 1440f)
    // Glare across the window.
    drawLine(
        Color.White.copy(alpha = 0.12f),
        Offset(winLeft + winW * 0.08f, winTop + winH * 0.22f),
        Offset(winLeft + winW * 0.30f, winTop + winH * 0.22f),
        strokeWidth = winH * 0.05f,
    )
}

/** A white hub with six teeth, turned to [angle] degrees. */
private fun DrawScope.drawReel(center: Offset, hub: Float, angle: Float) {
    drawCircle(Color(0xFFF2F2F2), radius = hub, center = center)
    rotate(angle, pivot = center) {
        for (i in 0 until 6) {
            val a = i * PI.toFloat() / 3f
            val tip = Offset(center.x + cos(a) * hub * 0.62f, center.y + sin(a) * hub * 0.62f)
            drawLine(Color(0xFF1C1C1E), center, tip, strokeWidth = hub * 0.22f)
        }
    }
    drawCircle(Color(0xFF1C1C1E), radius = hub * 0.30f, center = center)
}

private const val ASPECT = 100f / 63.8f
/** Hub radii of tape a second: about one turn of an empty reel every two seconds. */
private const val TAPE_SPEED = 3.2f
private const val DEGREES_PER_RADIAN = 57.29578f
