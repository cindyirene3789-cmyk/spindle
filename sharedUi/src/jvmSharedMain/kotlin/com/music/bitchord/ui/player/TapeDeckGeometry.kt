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
 * [ASPECT] times wider than tall). Two reels side by side over a deck plate
 * with the guide rollers and the head, the tape threaded between them.
 */
object ReelDeck {
    const val HEIGHT = 0.602f
    const val ASPECT = 1f / HEIGHT

    const val REEL_R = 0.228f
    const val LEFT_X = 0.24f
    const val RIGHT_X = 0.76f
    const val REELS_Y = 0.24f

    // Of the reel's radius.
    const val LABEL = 0.30f
    const val LABEL_RING = 0.34f
    const val CAP = 0.10f
    const val FULL_PACK = 0.88f
    const val EMPTY_PACK = 0.37f
    const val SPOKES = 3
    const val SPOKE_SWEEP = 46f
    const val SPOKE_INNER = 0.36f
    const val SPOKE_OUTER = 0.96f

    const val PLATE_LEFT = 0.057f
    const val PLATE_TOP = 0.465f
    const val PLATE_RIGHT = 0.943f
    const val PLATE_BOTTOM = 0.600f
    const val PLATE_CORNER = 0.018f
    const val PLATE_SCREW_R = 0.009f
    val PLATE_SCREWS = floatArrayOf(0.078f, 0.488f, 0.922f, 0.488f, 0.078f, 0.578f, 0.922f, 0.578f)

    const val ROLLER_R = 0.016f
    /** The four guide rollers, x then y, left to right. */
    val ROLLERS = floatArrayOf(0.211f, 0.512f, 0.371f, 0.548f, 0.626f, 0.548f, 0.789f, 0.512f)

    const val HEAD_X = 0.5f
    const val HEAD_Y = 0.525f
    const val HEAD_W = 0.066f
    const val HEAD_H = 0.058f

    /** Tape on the left reel [progress] of the way through, as a share of the reel's radius. */
    fun leftPack(progress: Float): Float = packRadius(EMPTY_PACK, FULL_PACK, 1f - progress)

    fun rightPack(progress: Float): Float = packRadius(EMPTY_PACK, FULL_PACK, progress)

    /**
     * The tape's path, as x,y pairs in deck widths: off the left pack (radius
     * [leftPack] of a reel), round the outside of the first roller, under the
     * middle two and the head, round the last roller and up onto the right pack.
     * It leaves each pack where a straight line to its roller just touches it,
     * so it moves as the packs grow and shrink.
     */
    fun tapePath(leftPack: Float, rightPack: Float): FloatArray {
        val r = ROLLER_R
        val r1x = ROLLERS[0]; val r1y = ROLLERS[1]
        val r2x = ROLLERS[2]; val r2y = ROLLERS[3]
        val r3x = ROLLERS[4]; val r3y = ROLLERS[5]
        val r4x = ROLLERS[6]; val r4y = ROLLERS[7]
        val off = tangentPoint(r1x - r, r1y, LEFT_X, REELS_Y, leftPack * REEL_R, towardLeft = true)
        val on = tangentPoint(r4x + r, r4y, RIGHT_X, REELS_Y, rightPack * REEL_R, towardLeft = false)
        return floatArrayOf(
            off[0], off[1],
            r1x - r, r1y,
            r1x, r1y + r,
            r2x, r2y + r,
            r3x, r3y + r,
            r4x, r4y + r,
            r4x + r, r4y,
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
fun tangentPoint(px: Float, py: Float, cx: Float, cy: Float, r: Float, towardLeft: Boolean): FloatArray {
    val d = hypot(px - cx, py - cy)
    if (d <= r) return floatArrayOf(cx, cy + r)
    val base = atan2(py - cy, px - cx)
    val spread = acos(r / d)
    // y grows downward, so turning by +spread from "down" heads left.
    val a = if (towardLeft) base + spread else base - spread
    return floatArrayOf(cx + cos(a) * r, cy + sin(a) * r)
}
