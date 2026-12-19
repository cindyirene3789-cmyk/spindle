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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
 * The CD player version of the vinyl layout: an open tray seen from above, a
 * silver disc with the cover printed on it turning in its well while the song
 * plays, a rainbow sheen that stays put as light would, and a small display
 * whose blue light shines while it plays and whose segments fill as the song
 * goes on ([progress]). Dragging across it scrubs, as on the tape looks.
 */
@Composable
internal fun CdPlayer(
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
    // Seconds played, kept per song; the disc stops where it was when the music pauses.
    val played = rememberTapeTravel(spin, trackKey, 1f)
    val tint = shellColour(style, palette)
    val angle: () -> Float = { CdDeck.discAngle(played.floatValue, progress().coerceIn(0f, 1f)) }
    BoxWithConstraints(modifier) {
        val frame = tapeFrame(
            maxWidth.value, maxHeight.value, LocalDensity.current.density, CdDeck.ASPECT,
            mountTopInset, maxDiscBottom, landscape, wholeDisc, fullScreen = false,
        )
        val w = frame.width
        val h = w * CdDeck.HEIGHT
        Box(Modifier.offset(frame.left.dp, frame.top.dp).size(w.dp, h.dp)) {
            // Reads no moving state, so it is drawn once rather than every frame the disc turns.
            Canvas(Modifier.fillMaxSize()) { drawCdTray(tint) }
            Canvas(Modifier.fillMaxSize()) { drawCdDisplay(progress().coerceIn(0f, 1f), running = spin) }
            val coverSide = w * CdDeck.DISC_R * CdDeck.PRINT_EDGE * 2f
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset((w * CdDeck.DISC_X - coverSide / 2f).dp, (w * CdDeck.DISC_Y - coverSide / 2f).dp)
                    .size(coverSide.dp)
                    .graphicsLayer {
                        rotationZ = angle()
                        alpha = coverAlpha()
                    }
                    .clip(CircleShape)
                    .then(if (labelPlacement != null) Modifier.onGloballyPositioned { labelPlacement(it, angle) } else Modifier),
            )
            Canvas(Modifier.fillMaxSize()) { drawCdFace() }
            Canvas(Modifier.fillMaxSize()) { drawCdSpindle(angle()) }
        }
    }
}

/**
 * The whole CD player in one go, for the share clip and other stills: drawn to
 * fill the current draw area, whose width is the deck's. The [cover] is cropped
 * square and printed on the disc turned by [angle]; without one the disc is
 * plain silver.
 */
fun DrawScope.drawCdDeck(cover: ImageBitmap?, angle: Float, progress: Float, running: Boolean, tint: Color) {
    drawCdTray(tint)
    drawCdDisplay(progress.coerceIn(0f, 1f), running)
    if (cover != null) drawCdCover(cover, angle)
    drawCdFace()
    drawCdSpindle(angle)
}

private fun DrawScope.drawCdCover(cover: ImageBitmap, angle: Float) {
    val w = size.width
    drawRoundCover(cover, Offset(w * CdDeck.DISC_X, w * CdDeck.DISC_Y), w * CdDeck.DISC_R * CdDeck.PRINT_EDGE, angle)
}

/**
 * Everything under the disc: the tray's shadow and brushed body in [tint], its
 * screws, the well the disc sits in, and a plain silver disc where the cover
 * goes, so a cover still loading leaves no hole.
 */
internal fun DrawScope.drawCdTray(tint: Color) {
    val w = size.width
    val h = size.height
    val corner = CornerRadius(w * CdDeck.CORNER)
    drawRoundRect(Color.Black.copy(alpha = 0.40f), topLeft = Offset(0f, h * 0.012f), size = size, cornerRadius = corner)
    val body = Size(w, h * 0.988f)
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.22f), tint, lerp(tint, Color.Black, 0.30f)), endY = body.height),
        size = body,
        cornerRadius = corner,
    )
    // Fine horizontal brushing.
    var y = w * 0.02f
    var row = 0
    while (y < body.height - w * 0.02f) {
        drawLine(
            if (row % 2 == 0) Color.White.copy(alpha = 0.035f) else Color.Black.copy(alpha = 0.05f),
            Offset(w * 0.02f, y),
            Offset(w * 0.98f, y),
            strokeWidth = w * 0.0012f,
        )
        y += w * 0.0045f
        row++
    }
    drawRoundRect(Color.White.copy(alpha = 0.28f), size = body, cornerRadius = corner, style = Stroke(w * 0.003f))
    val inset = w * 0.012f
    drawRoundRect(
        Color.Black.copy(alpha = 0.30f),
        topLeft = Offset(inset, inset),
        size = Size(body.width - inset * 2f, body.height - inset * 2f),
        cornerRadius = CornerRadius(w * (CdDeck.CORNER - 0.012f)),
        style = Stroke(w * 0.0018f),
    )
    for (i in CdDeck.SCREWS.indices step 2) drawCdScrew(Offset(w * CdDeck.SCREWS[i], w * CdDeck.SCREWS[i + 1]), w * CdDeck.SCREW_R)

    val c = Offset(w * CdDeck.DISC_X, w * CdDeck.DISC_Y)
    val well = w * CdDeck.WELL_R
    drawCircle(Brush.radialGradient(listOf(Color(0xFF0A0A0C), Color(0xFF16161A), Color(0xFF26262B)), center = c, radius = well), radius = well, center = c)
    drawCircle(Color.Black.copy(alpha = 0.55f), radius = well, center = c, style = Stroke(w * 0.010f))
    // Light catching the well's lower lip.
    drawArc(
        Color.White.copy(alpha = 0.22f),
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = c - Offset(well, well),
        size = Size(well * 2f, well * 2f),
        style = Stroke(w * 0.003f),
    )
    val disc = w * CdDeck.DISC_R
    drawCircle(Color.Black.copy(alpha = 0.45f), radius = disc * 1.01f, center = c + Offset(0f, w * 0.008f))
    drawCircle(
        Brush.radialGradient(listOf(Color(Steel.T1), Color(Steel.T3), Color(Steel.T2)), center = c, radius = disc),
        radius = disc,
        center = c,
    )
}

private fun DrawScope.drawCdScrew(c: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = 0.40f), radius = r * 1.15f, center = c + Offset(r * 0.15f, r * 0.25f))
    drawCircle(
        Brush.radialGradient(listOf(Color(Steel.T0), Color(Steel.T4), Color(Steel.T7)), center = c - Offset(r * 0.3f, r * 0.3f), radius = r * 1.6f),
        radius = r,
        center = c,
    )
    rotate(35f, pivot = c) {
        drawLine(Color(0xFF34343A), c - Offset(r * 0.62f, 0f), c + Offset(r * 0.62f, 0f), strokeWidth = r * 0.26f, cap = StrokeCap.Round)
    }
}

/**
 * The display under the disc: a dark blue screen with the power light, lit
 * while [running], and a row of segments lit [progress] of the way along.
 */
internal fun DrawScope.drawCdDisplay(progress: Float, running: Boolean) {
    val w = size.width
    val left = w * CdDeck.DISPLAY_LEFT
    val top = w * CdDeck.DISPLAY_TOP
    val screen = Size(w * (CdDeck.DISPLAY_RIGHT - CdDeck.DISPLAY_LEFT), w * (CdDeck.DISPLAY_BOTTOM - CdDeck.DISPLAY_TOP))
    val corner = CornerRadius(w * 0.014f)
    drawRoundRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset(left, top + w * 0.004f), size = screen, cornerRadius = corner)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF0B1A28), Color(0xFF06101A)), startY = top, endY = top + screen.height),
        topLeft = Offset(left, top),
        size = screen,
        cornerRadius = corner,
    )
    drawRoundRect(Color.White.copy(alpha = 0.18f), topLeft = Offset(left, top), size = screen, cornerRadius = corner, style = Stroke(w * 0.0018f))

    val light = Offset(w * CdDeck.LIGHT_X, w * CdDeck.LIGHT_Y)
    val lightR = w * CdDeck.LIGHT_R
    if (running) {
        drawCircle(
            Brush.radialGradient(listOf(BLUE_LIT.copy(alpha = 0.55f), Color.Transparent), center = light, radius = lightR * 2.8f),
            radius = lightR * 2.8f,
            center = light,
        )
    }
    drawCircle(if (running) BLUE_LIT else BLUE_DIM, radius = lightR, center = light)

    val lit = CdDeck.segmentsLit(progress)
    val from = w * CdDeck.SEGMENTS_LEFT
    val span = w * (CdDeck.SEGMENTS_RIGHT - CdDeck.SEGMENTS_LEFT)
    val step = span / CdDeck.SEGMENTS
    val segW = step * 0.62f
    val segH = screen.height * 0.36f
    val segTop = w * CdDeck.LIGHT_Y - segH / 2f
    for (k in 0 until CdDeck.SEGMENTS) {
        val x = from + step * k + (step - segW) / 2f
        drawRoundRect(
            if (k < lit) BLUE_LIT else BLUE_SEGMENT_OFF,
            topLeft = Offset(x, segTop),
            size = Size(segW, segH),
            cornerRadius = CornerRadius(segW * 0.25f),
        )
    }
}

/**
 * The silver over the cover: a soft lift, the fine rings of the data track, a
 * rainbow sheen in two bands opposite each other that stays put however the
 * disc turns, the mirror band and clear centre with its stacking ring, the clear
 * outer lip, and the hole.
 */
internal fun DrawScope.drawCdFace() {
    val w = size.width
    val c = Offset(w * CdDeck.DISC_X, w * CdDeck.DISC_Y)
    val r = w * CdDeck.DISC_R
    val printR = r * CdDeck.PRINT_EDGE
    val clearR = r * CdDeck.CLEAR

    drawCircle(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.16f)),
            center = c,
            radius = printR,
        ),
        radius = printR,
        center = c,
    )
    var ring = clearR
    var n = 0
    while (ring < printR) {
        drawCircle(
            if (n % 2 == 0) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f),
            radius = ring,
            center = c,
            style = Stroke(w * 0.0010f),
        )
        ring += r * 0.016f
        n++
    }
    val band = printR - clearR
    drawCircle(
        Brush.sweepGradient(colorStops = RAINBOW, center = c),
        radius = clearR + band / 2f,
        center = c,
        style = Stroke(band),
    )
    // A bright glint across the upper left, where the room's light would fall.
    drawArc(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.30f), Color.Transparent), center = c - Offset(r * 0.45f, r * 0.45f), radius = r * 0.8f),
        startAngle = 195f,
        sweepAngle = 60f,
        useCenter = true,
        topLeft = c - Offset(printR, printR),
        size = Size(printR * 2f, printR * 2f),
    )

    // Mirror band between the clear centre and the print.
    val mirror = r * 0.04f
    drawCircle(
        Brush.sweepGradient(listOf(Color(Steel.T0), Color(Steel.T5), Color(Steel.T1), Color(Steel.T6), Color(Steel.T0)), center = c),
        radius = clearR + mirror / 2f,
        center = c,
        style = Stroke(mirror),
    )
    drawCircle(Color(0xFF2A2A30).copy(alpha = 0.86f), radius = clearR, center = c)
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), center = c - Offset(clearR * 0.4f, clearR * 0.4f), radius = clearR),
        radius = clearR,
        center = c,
    )
    drawCircle(Color.White.copy(alpha = 0.22f), radius = r * CdDeck.STACK_RING, center = c, style = Stroke(w * 0.0030f))
    drawCircle(Color.Black.copy(alpha = 0.30f), radius = r * CdDeck.STACK_RING + w * 0.003f, center = c, style = Stroke(w * 0.0015f))

    // Clear outer lip and its edges.
    drawCircle(Color.White.copy(alpha = 0.14f), radius = (printR + r) / 2f, center = c, style = Stroke(r - printR))
    drawCircle(Color.White.copy(alpha = 0.55f), radius = r - w * 0.0008f, center = c, style = Stroke(w * 0.0016f))
    drawCircle(Color.Black.copy(alpha = 0.35f), radius = printR, center = c, style = Stroke(w * 0.0012f))

    drawCircle(Color(0xFF0A0A0C), radius = r * CdDeck.HOLE, center = c)
}

/** The chrome hub through the hole, its three clips turning with the disc by [angle]. */
internal fun DrawScope.drawCdSpindle(angle: Float) {
    val w = size.width
    val c = Offset(w * CdDeck.DISC_X, w * CdDeck.DISC_Y)
    val hub = w * CdDeck.DISC_R * CdDeck.SPINDLE
    drawCircle(Color.Black.copy(alpha = 0.40f), radius = hub * 1.08f, center = c + Offset(0f, hub * 0.12f))
    drawCircle(
        Brush.radialGradient(listOf(Color(Steel.T0), Color(Steel.T4), Color(Steel.T7)), center = c - Offset(hub * 0.3f, hub * 0.3f), radius = hub * 1.5f),
        radius = hub,
        center = c,
    )
    rotate(angle, pivot = c) {
        for (k in 0 until 3) {
            rotate(k * 120f, pivot = c) {
                val clip = c - Offset(0f, hub * 0.62f)
                drawCircle(Color(0xFF26262B), radius = hub * 0.20f, center = clip)
                drawCircle(Color.White.copy(alpha = 0.45f), radius = hub * 0.07f, center = clip - Offset(hub * 0.05f, hub * 0.05f))
            }
        }
    }
    drawCircle(Color(Steel.T9), radius = hub * 0.18f, center = c)
    drawCircle(Color.Black.copy(alpha = 0.45f), radius = hub, center = c, style = Stroke(hub * 0.08f))
}

private val BLUE_LIT = Color(0xFF5CC8FF)
private val BLUE_DIM = Color(0xFF16344C)
private val BLUE_SEGMENT_OFF = Color(0xFF102538)

/** Two thin rainbows opposite each other, as a disc throws them under one light. */
private val RAINBOW: Array<Pair<Float, Color>> = run {
    val hues = listOf(0xFFFF5FA8, 0xFFFFD54A, 0xFF5CF0A0, 0xFF4FC3FF, 0xFF9A7BFF).map { Color(it) }
    fun bandAt(start: Float, width: Float): List<Pair<Float, Color>> =
        listOf(start to Color.Transparent) +
            hues.mapIndexed { i, hue -> (start + width * (i + 1) / (hues.size + 1)) to hue.copy(alpha = 0.32f) } +
            listOf((start + width) to Color.Transparent)
    (bandAt(0.04f, 0.16f) + bandAt(0.54f, 0.16f) + listOf(1f to Color.Transparent)).toTypedArray()
}
