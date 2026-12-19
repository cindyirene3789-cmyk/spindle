package com.music.bitchord.ui.player

import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where everything on the cassette sits, as fractions of its face: x of the
 * width, y of the height. The player, the share clip and the widget all draw
 * from these, so the three can't drift apart.
 */
object CassetteFace {
    /** Width over height: a real compact cassette's 100 by 63.8 mm face. */
    const val ASPECT = 100f / 63.8f

    // Of the width.
    const val CORNER = 0.045f
    const val RIM = 0.012f
    const val FRAME_INSET = 0.028f
    const val SCREW_R = 0.017f
    const val BOTTOM_SCREW_R = 0.015f
    const val ROUND_HOLE_R = 0.018f
    const val SQUARE_HOLE = 0.030f
    const val TRACK_DOT_R = 0.009f
    const val LABEL_CORNER = 0.015f

    /** Corner screws, x then y. */
    val SCREWS = floatArrayOf(0.045f, 0.075f, 0.955f, 0.075f, 0.045f, 0.925f, 0.955f, 0.925f)

    // The cover, filling the label.
    const val LABEL_LEFT = 0.075f
    const val LABEL_TOP = 0.085f
    const val LABEL_RIGHT = 0.925f
    const val LABEL_BOTTOM = 0.66f

    // The dark window the reels show through. Rounded ends: corner = half its height.
    const val WINDOW_LEFT = 0.20f
    const val WINDOW_TOP = 0.30f
    const val WINDOW_RIGHT = 0.80f
    const val WINDOW_BOTTOM = 0.60f
    const val LEFT_REEL_X = 0.33f
    const val RIGHT_REEL_X = 0.67f

    // Of the window's height.
    const val HUB = 0.22f
    const val FULL_PACK = 0.47f

    // The dotted track under the label, with the dot at how far the song is.
    const val TRACK_Y = 0.725f
    const val TRACK_LEFT = 0.20f
    const val TRACK_RIGHT = 0.80f
    const val TRACK_TICKS = 40

    // The raised strip at the foot, wider at the bottom.
    const val STRIP_TOP = 0.79f
    const val STRIP_TOP_LEFT = 0.22f
    const val STRIP_TOP_RIGHT = 0.78f
    const val STRIP_BOTTOM_LEFT = 0.15f
    const val STRIP_BOTTOM_RIGHT = 0.85f
    const val BOTTOM_SCREW_Y = 0.85f
    const val HOLES_Y = 0.905f
    val ROUND_HOLES_X = floatArrayOf(0.30f, 0.70f)
    val SQUARE_HOLES_X = floatArrayOf(0.40f, 0.60f)

    /** Tape on the reel that gives it up, [progress] of the way through: shrinks from full to the hub. */
    fun leftPack(progress: Float): Float = packRadius(HUB, FULL_PACK, 1f - progress)

    fun rightPack(progress: Float): Float = packRadius(HUB, FULL_PACK, progress)
}

/**
 * The reel-to-reel deck, as fractions of its width for both x and y (it is
 * [HEIGHT] times taller than wide). A deck stood on end: the reel giving up
 * tape at the lower left, the one taking it up at the upper right, the tape
 * running between them up the left side past three guide rollers and the head.
 */
object ReelDeck {
    const val HEIGHT = 1.10f
    const val ASPECT = 1f / HEIGHT

    const val REEL_R = 0.30f
    const val LEFT_X = 0.30f
    const val LEFT_Y = 0.80f
    const val RIGHT_X = 0.70f
    const val RIGHT_Y = 0.30f

    // Of the reel's radius.
    /** The solid middle of the flange; the windows start here. */
    const val HUB = 0.44f
    /** The inner edge of the metal rim; the windows end here. */
    const val RIM = 0.955f
    const val CAP = 0.075f
    const val FULL_PACK = 0.90f
    const val EMPTY_PACK = 0.46f
    const val WINDOWS = 3
    /** How far round each window runs, in degrees; the metal between is the rest of its third. */
    const val WINDOW_SWEEP = 83f

    const val ROLLER_R = 0.022f
    /** The guide rollers, x then y, in the order the tape meets them: low, middle, top. */
    val ROLLERS = floatArrayOf(0.05f, 0.46f, 0.18f, 0.40f, 0.30f, 0.10f)

    const val HEAD_X = 0.235f
    const val HEAD_Y = 0.27f
    const val HEAD_W = 0.09f
    const val HEAD_H = 0.12f

    /** The small panel with the running light, beside the tape above the head. */
    const val LIGHT_X = 0.19f
    const val LIGHT_Y = 0.165f

    /** Tape on the reel that gives it up, [progress] of the way through. */
    fun leftPack(progress: Float): Float = packRadius(EMPTY_PACK, FULL_PACK, 1f - progress)

    fun rightPack(progress: Float): Float = packRadius(EMPTY_PACK, FULL_PACK, progress)

    /**
     * The tape's path, as x,y pairs in deck widths: off the left side of the
     * lower pack (radius [leftPack] of a reel), over the low roller, under the
     * middle one, up across the head, over the top roller and onto the top of
     * the upper pack. It leaves each pack where a straight line to its roller
     * just touches it, so it moves as the packs grow and shrink.
     */
    fun tapePath(leftPack: Float, rightPack: Float): FloatArray {
        val r = ROLLER_R
        val lowX = ROLLERS[0]; val lowY = ROLLERS[1]
        val midX = ROLLERS[2]; val midY = ROLLERS[3]
        val topX = ROLLERS[4]; val topY = ROLLERS[5]
        // The tape meets the lower pack on its left side and the upper pack on its top.
        val off = tangentPoints(lowX - r, lowY, LEFT_X, LEFT_Y, leftPack * REEL_R).minBy { it[0] }
        val on = tangentPoints(topX, topY - r, RIGHT_X, RIGHT_Y, rightPack * REEL_R).minBy { it[1] }
        return floatArrayOf(
            off[0], off[1],
            lowX - r, lowY,
            lowX, lowY - r,
            midX, midY + r,
            midX + r, midY,
            topX - r, topY,
            topX, topY - r,
            on[0], on[1],
        )
    }
}

/**
 * The radius of a pack of tape holding [share] of all of it, between [empty]
 * and [full]. Tape is wound, so it is the area that grows evenly, not the radius.
 */
fun packRadius(empty: Float, full: Float, share: Float): Float {
    val s = share.coerceIn(0f, 1f)
    return sqrt(empty * empty + (full * full - empty * empty) * s)
}

/**
 * Where a straight line from the point ([px], [py]) just touches the circle at
 * ([cx], [cy]) with radius [r]: of the two such points, the one on the left
 * when [towardLeft], else the right. A point inside the circle gets its lowest point.
 */
/** Both points where a straight line from ([px], [py]) just touches the circle; see [tangentPoint]. */
fun tangentPoints(px: Float, py: Float, cx: Float, cy: Float, r: Float): List<FloatArray> =
    listOf(tangentPoint(px, py, cx, cy, r, towardLeft = true), tangentPoint(px, py, cx, cy, r, towardLeft = false))

fun tangentPoint(px: Float, py: Float, cx: Float, cy: Float, r: Float, towardLeft: Boolean): FloatArray {
    val d = hypot(px - cx, py - cy)
    if (d <= r) return floatArrayOf(cx, cy + r)
    val base = atan2(py - cy, px - cx)
    val spread = acos(r / d)
    // y grows downward, so turning by +spread from "down" heads left.
    val a = if (towardLeft) base + spread else base - spread
    return floatArrayOf(cx + cos(a) * r, cy + sin(a) * r)
}

/**
 * The CD player, as fractions of its width for both x and y (it is [HEIGHT]
 * times taller than wide): an open tray seen from above, the disc in its well,
 * and below it a small display with the power light and a row of segments that
 * fill as the song plays. Shared by the player, the widget and the share clip.
 */
object CdDeck {
    const val HEIGHT = 1.18f
    const val ASPECT = 1f / HEIGHT
    const val CORNER = 0.07f

    const val DISC_X = 0.5f
    const val DISC_Y = 0.50f
    const val DISC_R = 0.43f
    /** The recess the disc sits in. */
    const val WELL_R = 0.455f

    // Of the disc's radius, after a real 120 mm disc.
    /** The spindle hole. */
    const val HOLE = 0.125f
    /** The chrome hub that grips the disc, a little wider than the hole. */
    const val SPINDLE = 0.15f
    /** The raised stacking ring on the clear centre. */
    const val STACK_RING = 0.27f
    /** Where the clear centre ends and the printed face begins. */
    const val CLEAR = 0.38f
    /** Where the printed face ends and the clear outer lip begins. */
    const val PRINT_EDGE = 0.975f

    const val DISPLAY_LEFT = 0.10f
    const val DISPLAY_RIGHT = 0.90f
    const val DISPLAY_TOP = 1.005f
    const val DISPLAY_BOTTOM = 1.105f
    /** The blue power light, inside the display at its left end. */
    const val LIGHT_X = 0.155f
    const val LIGHT_Y = (DISPLAY_TOP + DISPLAY_BOTTOM) / 2f
    const val LIGHT_R = 0.014f
    const val SEGMENTS_LEFT = 0.22f
    const val SEGMENTS_RIGHT = 0.86f
    const val SEGMENTS = 24

    /** The four screws, x then y, one near each corner. */
    val SCREWS = floatArrayOf(0.055f, 0.055f, 0.945f, 0.055f, 0.055f, HEIGHT - 0.055f, 0.945f, HEIGHT - 0.055f)
    const val SCREW_R = 0.012f

    /** Degrees a second while playing: about one turn every 1.7 s, steady enough to read the cover. */
    const val SPIN_DEG_PER_SEC = 210f
    /** Extra turns over the whole song, so a scrub visibly turns the disc. */
    const val SCRUB_TURNS = 2f

    /** Segments lit [progress] of the way through the song: none at the start, all at the end. */
    fun segmentsLit(progress: Float): Int = (progress.coerceIn(0f, 1f) * SEGMENTS + 0.5f).toInt().coerceIn(0, SEGMENTS)

    /** Where the disc has turned to, in degrees, after [playedSeconds] of playing and at [progress] through the song. */
    fun discAngle(playedSeconds: Float, progress: Float): Float =
        (playedSeconds * SPIN_DEG_PER_SEC + progress.coerceIn(0f, 1f) * SCRUB_TURNS * 360f) % 360f
}

/**
 * Open Reel: two big reels filling the player, one up on the right and one down
 * on the left, both running off the screen's edges, with the tape threaded
 * between them past three rollers and the head. Measured upright, in widths of
 * the deck for both x and y (it is [HEIGHT] widths tall); sideways the same
 * picture is turned a quarter turn ([sideways]). The tape runs off the lower
 * reel onto the upper one as the song goes on.
 */
object OpenReelDeck {
    const val HEIGHT = 1.70f

    const val REEL_R = 0.42f
    const val UPPER_X = 0.76f
    const val UPPER_Y = 0.40f
    const val LOWER_X = 0.22f
    const val LOWER_Y = 1.28f

    // Of the reel's radius.
    /** The inner edge of the rim; the cover is printed inside it. */
    const val RIM = 0.965f
    /** The chrome hub with its three spokes. */
    const val HUB = 0.095f
    const val FULL_PACK = 0.90f
    const val EMPTY_PACK = 0.40f

    const val ROLLER_R = 0.024f
    /** The guide rollers, x then y, in the order the tape meets them: low, middle, top. */
    val ROLLERS = floatArrayOf(0.05f, 0.84f, 0.17f, 0.66f, 0.26f, 0.34f)
    const val HEAD_W = 0.10f
    const val HEAD_H = 0.13f
    /** How far the running light sits to the left of the tape, square to it. */
    const val LIGHT_GAP = 0.085f

    /** Tape on the lower reel, which gives it up, [progress] of the way through. */
    fun lowerPack(progress: Float): Float = packRadius(EMPTY_PACK, FULL_PACK, 1f - progress)

    fun upperPack(progress: Float): Float = packRadius(EMPTY_PACK, FULL_PACK, progress)

    /**
     * The tape, as x,y pairs: off the left side of the lower pack (radius
     * [lowerPack] of a reel), up the left of the three rollers, over the top one
     * and onto the top of the upper pack, leaving each pack where a straight
     * line to its roller just touches it.
     */
    fun tapePath(lowerPack: Float, upperPack: Float): FloatArray {
        val r = ROLLER_R
        val low = floatArrayOf(ROLLERS[0] - r, ROLLERS[1])
        val off = tangentPoints(low[0], low[1], LOWER_X, LOWER_Y, lowerPack * REEL_R).minBy { it[0] }
        val over = floatArrayOf(ROLLERS[4], ROLLERS[5] - r)
        val on = tangentPoints(over[0], over[1], UPPER_X, UPPER_Y, upperPack * REEL_R).minBy { it[1] }
        return floatArrayOf(
            off[0], off[1],
            low[0], low[1],
            ROLLERS[2] - r, ROLLERS[3],
            ROLLERS[4] - r, ROLLERS[5],
            over[0], over[1],
            on[0], on[1],
        )
    }

    /** The head sits on the tape halfway between the middle and top rollers: its centre, x then y. */
    fun head(): FloatArray {
        val r = ROLLER_R
        return floatArrayOf((ROLLERS[2] + ROLLERS[4]) / 2f - r, (ROLLERS[3] + ROLLERS[5]) / 2f)
    }

    /** How far that stretch of tape leans from upright, in degrees, positive leaning right going up. */
    fun headTilt(): Float =
        Math.toDegrees(kotlin.math.atan2((ROLLERS[4] - ROLLERS[2]).toDouble(), (ROLLERS[3] - ROLLERS[5]).toDouble())).toFloat()

    /** The running light: on the tape's left, a third of the way from the head to the top roller. */
    fun light(): FloatArray {
        val h = head()
        val t = Math.toRadians(headTilt().toDouble())
        val along = 0.07f
        val x = h[0] + (kotlin.math.sin(t) * along).toFloat() - (kotlin.math.cos(t) * LIGHT_GAP).toFloat()
        val y = h[1] - (kotlin.math.cos(t) * along).toFloat() - (kotlin.math.sin(t) * LIGHT_GAP).toFloat()
        return floatArrayOf(x, y)
    }

    /** Where the upright point ([x], [y]) lands with the deck turned sideways: [HEIGHT] widths wide and one tall. */
    fun sideways(x: Float, y: Float): FloatArray = floatArrayOf(HEIGHT - y, x)

    /** Each reel's turn, in degrees, after [travel] empty-reel radii of tape at [progress]: the emptier reel turns faster. */
    fun reelAngle(travel: Float, progress: Float, pack: Float): Float =
        (travel * EMPTY_PACK / pack * DEGREES_PER_RADIAN_GEOMETRY + progress * 1080f) % 360f
}

private const val DEGREES_PER_RADIAN_GEOMETRY = 57.29578f
