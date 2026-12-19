package com.music.bitchord.ui.player

/**
 * The one steel every skin's metal is drawn in: the turntable's arm, the
 * cassette's screws and hubs, the reel decks' reels, rollers and head, the CD
 * player's tray parts and spindle, on screen and in the share clips on every
 * system. Ten satin tones from the brightest highlight ([T0]) to the deepest
 * shade ([T9]), each a touch cooler than neutral, as polished stainless is.
 * As ARGB, so Compose, Android's canvas and Skia all read the same numbers.
 */
object Steel {
    const val T0: Int = 0xFFF6F7F8.toInt()
    const val T1: Int = 0xFFE6E7E9.toInt()
    const val T2: Int = 0xFFD4D5D8.toInt()
    const val T3: Int = 0xFFC0C1C4.toInt()
    const val T4: Int = 0xFFABACB0.toInt()
    const val T5: Int = 0xFF96979B.toInt()
    const val T6: Int = 0xFF808185.toInt()
    const val T7: Int = 0xFF6A6B6F.toInt()
    const val T8: Int = 0xFF55565A.toInt()
    const val T9: Int = 0xFF404145.toInt()

    /** Brightest to deepest. */
    val TONES = intArrayOf(T0, T1, T2, T3, T4, T5, T6, T7, T8, T9)

    /** How bright a colour looks, 0 to 255. */
    fun lightness(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    /** The tone closest in brightness to [argb]. */
    fun nearest(argb: Int): Int = TONES.minBy { kotlin.math.abs(lightness(it) - lightness(argb)) }

    /** Whether [argb] reads as metal grey (little colour, not near black), which every skin draws from [TONES]. */
    fun isMetalGrey(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return maxOf(r, g, b) - minOf(r, g, b) <= 0x16 && maxOf(r, g, b) >= 0x40
    }
}
