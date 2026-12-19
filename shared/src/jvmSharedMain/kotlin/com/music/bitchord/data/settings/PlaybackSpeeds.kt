package com.music.bitchord.data.settings

import java.util.Locale
import kotlin.math.roundToInt

/** The playback speed slider: 0.5x to 2x in quarter steps. */
object PlaybackSpeeds {
    const val MIN = 0.5f
    const val MAX = 2f
    private const val STEP = 0.25f

    /** Stops between the two ends, as Compose's Slider counts them. */
    const val STEPS = ((MAX - MIN) / STEP).toInt() - 1

    /** A dragged value pulled onto the nearest quarter, inside the range. */
    fun snap(value: Float): Float =
        (MIN + ((value.coerceIn(MIN, MAX) - MIN) / STEP).roundToInt() * STEP)

    /** "1×", "1.25×", "0.5×": no trailing zeros. */
    fun label(speed: Float): String {
        val text = String.format(Locale.US, "%.2f", snap(speed)).trimEnd('0').trimEnd('.')
        return "$text\u00d7"
    }
}
