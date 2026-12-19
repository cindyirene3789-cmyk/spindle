package com.cindy.spindle.desktop.playback

import com.music.bitchord.playback.EqualizerFilter
import com.music.bitchord.playback.PeakLimiter
import com.music.bitchord.playback.audio.CrackleGenerator
import java.nio.ShortBuffer
import kotlin.math.abs

/**
 * Turns one decoded frame of 16-bit stereo into the bytes the Mac plays: the equaliser,
 * then the limiter that catches what a boost pushes past full scale, then the volume.
 * One per stream, used only by that stream's thread. With the equaliser off or flat
 * and no crackle, the samples go straight through with only the volume applied.
 */
class FrameShaper(sampleRate: Int, private val channels: Int) {
    private val filter = EqualizerFilter().apply { configure(sampleRate, channels) }
    private val limiter = PeakLimiter().apply { configure(sampleRate) }
    private val crackle = CrackleGenerator(0x5EED_C4AC_C1EL).apply { configure(sampleRate) }
    private var applied: AudioEngine.EqualizerTuning? = null
    private var scratch = FloatArray(0)

    /** A seek: the filters forget the old position. */
    fun flush() {
        filter.flush()
        limiter.reset()
    }

    /** Shapes [count] samples from [samples] (from its position) into [out] as little-endian 16-bit. */
    fun shape(samples: ShortBuffer, count: Int, volume: Float, tuning: AudioEngine.EqualizerTuning, out: ByteArray, crackleOn: Boolean = false) {
        if (tuning !== applied) {
            filter.setTuning(tuning.enabled, tuning.curve, tuning.balance)
            applied = tuning
        }
        val start = samples.position()
        if (filter.isTransparent && !crackleOn) {
            limiter.reset()
            for (i in 0 until count) write(out, i, samples.get(start + i) * volume)
            return
        }
        if (scratch.size < count) scratch = FloatArray(count)
        for (i in 0 until count) scratch[i] = samples.get(start + i) / 32768f
        val frames = count / channels
        if (!filter.isTransparent) filter.process(scratch, frames)
        // Record crackle goes in before the limiter, as on the phone.
        if (crackleOn) {
            for (f in 0 until frames) {
                val left = crackle.next()
                // The right side shares the pops but not all the hiss: a needle in a groove, not a mono click.
                val right = left * 0.85f + crackle.hissOnly() * 0.15f
                for (c in 0 until channels) scratch[f * channels + c] += if (c % 2 == 0) left else right
            }
        }
        for (f in 0 until frames) {
            val base = f * channels
            var peak = 0f
            for (c in 0 until channels) peak = maxOf(peak, abs(scratch[base + c]))
            // 0 when switched off, so the limiter lets go smoothly instead of jumping.
            val trim = limiter.gainFor(if (tuning.limiter) peak else 0f) * volume * 32768f
            for (c in 0 until channels) write(out, base + c, scratch[base + c] * trim)
        }
    }

    private fun write(out: ByteArray, index: Int, value: Float) {
        val v = value.toInt().coerceIn(-32768, 32767)
        out[index * 2] = (v and 0xFF).toByte()
        out[index * 2 + 1] = (v shr 8 and 0xFF).toByte()
    }
}
