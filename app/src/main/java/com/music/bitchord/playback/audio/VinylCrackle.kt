package com.music.bitchord.playback.audio

import com.music.bitchord.data.settings.AppSettings
import kotlin.math.exp

/**
 * The record-crackle stage: soft surface hiss with a few dust pops a second,
 * added to the music before the loudness limiter, so it pauses, seeks and
 * changes speed with the song for free. Made from noise here rather than a
 * recording, so there is no sample to license or ship.
 *
 * Off by default, and while off it returns before touching a sample, keeping
 * the chain byte-identical (see [DspChain]).
 */
class VinylCrackle(
    private val isEnabled: () -> Boolean = { AppSettings.vinylCrackle.value },
    seed: Long = 0x5EED_C4AC_C1EL,
) : FloatAudioProcessor {
    private val generator = CrackleGenerator(seed)
    private var channels = AudioBlock.DEFAULT_CHANNELS

    override fun configure(sampleRate: Int, channelCount: Int) {
        channels = channelCount.coerceAtLeast(1)
        generator.configure(sampleRate)
    }

    override fun process(block: AudioBlock) {
        if (!isEnabled() || block.frameCount == 0) return
        val samples = block.samples
        val ch = block.channelCount
        var i = 0
        for (frame in 0 until block.frameCount) {
            val left = generator.next()
            // The right side shares the pops but not all the hiss, which is what
            // makes it sound like a needle in a groove rather than a mono click.
            val right = left * 0.85f + generator.hissOnly() * 0.15f
            for (c in 0 until ch) {
                samples[i] += if (c % 2 == 0) left else right
                i++
            }
        }
    }

    override fun flush() = Unit

    override fun reset() {
        generator.reset()
    }
}

/**
 * The noise itself, one sample at a time, from a seeded generator so a test
 * can count exactly what it makes.
 */
class CrackleGenerator(private val seed: Long) {
    private var state = seed
    private var sampleRate = 48_000
    private var popChancePerSample = POPS_PER_SECOND / sampleRate
    private var popDecay = decayFor(sampleRate)
    private var pop = 0f
    private var hissLow = 0f

    fun configure(sampleRate: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8_000)
        popChancePerSample = POPS_PER_SECOND / this.sampleRate
        popDecay = decayFor(this.sampleRate)
    }

    fun reset() {
        state = seed
        pop = 0f
        hissLow = 0f
    }

    /** One sample of crackle: hiss plus whatever pop is ringing out. */
    fun next(): Float {
        if (uniform() < popChancePerSample) {
            // Most pops are faint; one in eight is a proper tick.
            val loud = uniform() < 0.125f
            val size = if (loud) LOUD_POP else SOFT_POP * (0.4f + 0.6f * uniform())
            pop = if (uniform() < 0.5f) size else -size
        }
        val out = pop + hissOnly()
        pop *= popDecay
        return out
    }

    /** Surface hiss alone: noise rolled off above a few kHz so it reads as warm, not as static. */
    fun hissOnly(): Float {
        val white = uniform() * 2f - 1f
        hissLow += (white - hissLow) * 0.35f
        return hissLow * HISS
    }

    private fun uniform(): Float {
        // xorshift64: fast, allocation-free, fine for noise.
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        state = x
        return ((x ushr 40).toFloat() / (1L shl 24).toFloat())
    }

    companion object {
        const val POPS_PER_SECOND = 7f
        const val SOFT_POP = 0.018f
        const val LOUD_POP = 0.045f
        const val HISS = 0.0035f

        /** A pop rings out over about 1.5 ms. */
        private fun decayFor(sampleRate: Int): Float = exp(-1f / (0.0015f * sampleRate))
    }
}
