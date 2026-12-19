package com.music.bitchord.playback.audio

import kotlin.math.exp

/**
 * The noise itself, one sample at a time, from a seeded generator so a test
 * can count exactly what it makes. Shared, so the computer app crackles the
 * same way the phone does.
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
