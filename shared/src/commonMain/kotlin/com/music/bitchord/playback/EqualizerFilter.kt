package com.music.bitchord.playback

import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The equaliser itself, on interleaved float samples: every section in [EqLayout],
 * the pre-amp and left/right balance. Shared so the phone and the Mac shape sound
 * with exactly the same filters; each wraps it in its own audio pipeline.
 *
 * ## State-variable filters
 *
 * Implemented as two-integrator state-variable sections using the bilinear
 * transform with frequency pre-warping (the standard trapezoidal SVF). Chosen
 * because SVFs decouple frequency from Q — changing gain or bandwidth does not
 * shift the centre — and because their internal states stay bounded under
 * parameter modulation, which lets the user drag a band smoothly without
 * generating transients.
 *
 * ## Gliding
 *
 * Every slider change is a target, not a step. Coefficients are updated once per
 * [GLIDE_FRAMES] frames, chasing the target curve smoothly. This turns an abrupt
 * preset switch into a short, inaudible glide instead of a transient that would
 * clip or click.
 *
 * Output is not clamped: a boost can land past full scale, and the caller decides
 * what catches it (a [PeakLimiter], or a limiter later in its chain).
 */
class EqualizerFilter {

    /** What the filter is aiming at. Swapped whole, never mutated in place. */
    private class Tuning(val curve: EqCurve, val balance: Float) {
        companion object {
            val OFF = Tuning(EqCurve.FLAT, 0f)
        }
    }

    @Volatile
    private var target: Tuning = Tuning.OFF

    var channelCount = 0
        private set
    var sampleRate = 0
        private set

    private val currentGainDb = FloatArray(EqLayout.SLOTS)
    private val currentQ = FloatArray(EqLayout.SLOTS) { 0.707f }
    private var currentPreampDb = 0f
    private var currentBalance = 0f

    private val coeffA1 = FloatArray(EqLayout.SLOTS)
    private val coeffA2 = FloatArray(EqLayout.SLOTS)
    private val coeffA3 = FloatArray(EqLayout.SLOTS)
    private val mixInput = FloatArray(EqLayout.SLOTS)
    private val mixBand = FloatArray(EqLayout.SLOTS)
    private val mixLow = FloatArray(EqLayout.SLOTS)

    /** Which sections are worth running this sub-block, and how many. */
    private val activeSlots = IntArray(EqLayout.SLOTS)
    private val running = BooleanArray(EqLayout.SLOTS)

    /** Two integrator states per section, per channel. */
    private var state = FloatArray(0)

    /** Output trim per channel: make-up attenuation, and balance where stereo. */
    private var channelGain = FloatArray(0)

    /** Whether the last block came out altered. */
    var isShaping: Boolean = false
        private set

    /**
     * Aims the equaliser. Called from whoever owns the settings, not from the
     * audio thread; nothing here is read until the next sub-block boundary.
     *
     * `enabled = false` is a flat curve and a centred balance rather than a
     * bypass flag, so switching the equaliser off glides down to nothing like
     * every other change instead of cutting the current curve out from under a
     * playing track.
     */
    fun setTuning(enabled: Boolean, curve: EqCurve, balance: Float) {
        val normalized = if (enabled) normalizeCurve(curve) else EqCurve.FLAT
        target = if (enabled) Tuning(normalized, balance.coerceIn(-1f, 1f)) else Tuning.OFF
    }

    val isEnabled: Boolean
        get() = target !== Tuning.OFF

    /** Nothing to do: aimed at flat and already there, so samples pass through untouched. */
    val isTransparent: Boolean
        get() {
            val tuning = target
            return isFlat(tuning) && isSettled(tuning)
        }

    /** Sets the format. Keeps filter state when the shape is unchanged; jumps straight to the target. */
    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        val requiredSize = channelCount * EqLayout.SLOTS * 2
        if (state.size != requiredSize) {
            state = FloatArray(requiredSize)
        }
        if (channelGain.size != channelCount) {
            channelGain = FloatArray(channelCount) { 1f }
        }
        running.fill(false)
        snapToTarget()
    }

    /** A discontinuity (seek, new stream): forget the past, start at the target. */
    fun flush() {
        state.fill(0f)
        running.fill(false)
        snapToTarget()
    }

    /** Back to unconfigured. */
    fun reset() {
        state = FloatArray(0)
        channelGain = FloatArray(0)
        running.fill(false)
        isShaping = false
        channelCount = 0
        sampleRate = 0
    }

    /**
     * Shapes [frameCount] frames of interleaved samples in place, starting at
     * [samples]`[0]`. Headroom is kept: nothing is clamped to [-1, 1].
     */
    fun process(samples: FloatArray, frameCount: Int) {
        if (frameCount <= 0 || channelCount < 1 || sampleRate <= 0) return

        val tuning = target
        if (isFlat(tuning) && isSettled(tuning)) {
            isShaping = false
            return
        }
        isShaping = true

        var remaining = frameCount
        var frameOffset = 0
        while (remaining > 0) {
            val subBlock = min(remaining, GLIDE_FRAMES)
            glideTowards(tuning)
            val active = prepareSections()
            prepareChannelGains()

            for (f in 0 until subBlock) {
                val baseIdx = (frameOffset + f) * channelCount
                for (channel in 0 until channelCount) {
                    var sample = samples[baseIdx + channel]
                    for (index in 0 until active) {
                        sample = section(activeSlots[index], channel, sample)
                    }
                    samples[baseIdx + channel] = sample * channelGain[channel]
                }
            }
            flushDenormals(active)
            frameOffset += subBlock
            remaining -= subBlock
        }
    }

    private fun normalizeCurve(curve: EqCurve): EqCurve {
        val exactSize = curve.gainsDb.size == EqLayout.SLOTS && curve.qs.size == EqLayout.SLOTS
        if (exactSize && curve.preampDb.isFinite() &&
            curve.gainsDb.all { it.isFinite() } &&
            curve.qs.all { it.isFinite() && it > 0f }
        ) {
            return curve
        }
        val gains = FloatArray(EqLayout.SLOTS) { slot ->
            curve.gainsDb.getOrElse(slot) { 0f }.takeIf { it.isFinite() } ?: 0f
        }
        val qs = FloatArray(EqLayout.SLOTS) { slot ->
            curve.qs.getOrElse(slot) { EqLayout.MANUAL_SHELF_Q }
                .takeIf { it.isFinite() && it > 0f } ?: EqLayout.MANUAL_SHELF_Q
        }
        val preamp = curve.preampDb.takeIf { it.isFinite() } ?: 0f
        return EqCurve(gains, qs, preamp)
    }

    // ---- Gliding -----------------------------------------------------------

    private fun snapToTarget() {
        val tuning = target
        tuning.curve.gainsDb.copyInto(currentGainDb)
        tuning.curve.qs.copyInto(currentQ)
        currentPreampDb = tuning.curve.preampDb
        currentBalance = tuning.balance
    }

    private fun glideTowards(tuning: Tuning) {
        for (slot in 0 until EqLayout.SLOTS) {
            currentGainDb[slot] = linearGlide(currentGainDb[slot], tuning.curve.gainsDb[slot])
            currentQ[slot] = geometricGlide(currentQ[slot], tuning.curve.qs[slot])
        }
        currentPreampDb = linearGlide(currentPreampDb, tuning.curve.preampDb)
        currentBalance = linearGlide(currentBalance, tuning.balance)
    }

    private fun linearGlide(current: Float, target: Float): Float =
        current + (target - current) * GLIDE_RATE

    private fun geometricGlide(current: Float, target: Float): Float {
        val from = ln(current.coerceAtLeast(MIN_Q))
        val to = ln(target.coerceAtLeast(MIN_Q))
        return exp(from + (to - from) * GLIDE_RATE)
    }

    private fun isFlat(tuning: Tuning): Boolean =
        abs(tuning.balance) < SETTLED_BALANCE &&
            abs(tuning.curve.preampDb) < SETTLED_DB &&
            tuning.curve.gainsDb.all { abs(it) < SETTLED_DB }

    private fun isSettled(tuning: Tuning): Boolean {
        if (abs(currentBalance - tuning.balance) >= SETTLED_BALANCE) return false
        if (abs(currentPreampDb - tuning.curve.preampDb) >= SETTLED_DB) return false
        for (slot in 0 until EqLayout.SLOTS) {
            if (abs(currentGainDb[slot] - tuning.curve.gainsDb[slot]) >= SETTLED_DB) return false
        }
        return true
    }

    // ---- Coefficients ------------------------------------------------------

    private fun prepareSections(): Int {
        var active = 0
        for (slot in 0 until EqLayout.SLOTS) {
            if (abs(currentGainDb[slot]) >= SETTLED_DB) {
                updateCoefficients(slot)
                activeSlots[active++] = slot
                running[slot] = true
            } else if (running[slot]) {
                clearState(slot)
                running[slot] = false
            }
        }
        return active
    }

    private fun updateCoefficients(slot: Int) {
        if (sampleRate <= 0) return
        val spec = EqLayout.slots[slot]
        val a = 10f.pow(currentGainDb[slot] / 40f)
        val q = currentQ[slot].coerceAtLeast(MIN_Q)
        val base = tan(PI * usableFrequency(spec.frequencyHz) / sampleRate).toFloat()
        val g: Float
        val k: Float
        when (spec.kind) {
            FilterKind.BELL -> {
                g = base
                k = 1f / (q * a)
                mixInput[slot] = 1f
                mixBand[slot] = k * (a * a - 1f)
                mixLow[slot] = 0f
            }
            FilterKind.LOW_SHELF -> {
                g = base / sqrt(a)
                k = 1f / q
                mixInput[slot] = 1f
                mixBand[slot] = k * (a - 1f)
                mixLow[slot] = a * a - 1f
            }
            FilterKind.HIGH_SHELF -> {
                g = base * sqrt(a)
                k = 1f / q
                mixInput[slot] = a * a
                mixBand[slot] = k * (1f - a) * a
                mixLow[slot] = 1f - a * a
            }
        }
        val d = 1f / (1f + g * (g + k))
        coeffA1[slot] = d
        coeffA2[slot] = g * d
        coeffA3[slot] = g * (g * d)
    }

    private fun usableFrequency(hz: Float): Float =
        hz.coerceIn(MIN_HZ, sampleRate * MAX_FREQUENCY_FRACTION)

    private fun prepareChannelGains() {
        val preamp = 10f.pow(currentPreampDb / 20f)
        if (channelCount == 2) {
            channelGain[0] = preamp * min(1f, 1f - currentBalance)
            channelGain[1] = preamp * min(1f, 1f + currentBalance)
        } else {
            channelGain.fill(preamp)
        }
    }

    // ---- Filter ------------------------------------------------------------

    private fun section(slot: Int, channel: Int, input: Float): Float {
        val i = (channel * EqLayout.SLOTS + slot) * 2
        val ic1 = state[i]
        val ic2 = state[i + 1]
        val v3 = input - ic2
        val v1 = coeffA1[slot] * ic1 + coeffA2[slot] * v3
        val v2 = ic2 + coeffA2[slot] * ic1 + coeffA3[slot] * v3
        state[i] = 2f * v1 - ic1
        state[i + 1] = 2f * v2 - ic2
        return mixInput[slot] * input + mixBand[slot] * v1 + mixLow[slot] * v2
    }

    private fun clearState(slot: Int) {
        for (channel in 0 until channelCount) {
            val i = (channel * EqLayout.SLOTS + slot) * 2
            state[i] = 0f
            state[i + 1] = 0f
        }
    }

    private fun flushDenormals(active: Int) {
        for (index in 0 until active) {
            val slot = activeSlots[index]
            for (channel in 0 until channelCount) {
                val i = (channel * EqLayout.SLOTS + slot) * 2
                if (abs(state[i]) < DENORMAL_FLOOR) state[i] = 0f
                if (abs(state[i + 1]) < DENORMAL_FLOOR) state[i + 1] = 0f
            }
        }
    }

    companion object {
        /** Frames between coefficient updates. ~1.5 ms at 44.1 kHz. */
        const val GLIDE_FRAMES = 64

        /** Per-sub-block glide fraction. ~18 ms time constant — a fast drag still tracks. */
        private const val GLIDE_RATE = 0.08f

        /** Below this a band is doing nothing anyone can hear, so it counts as flat. */
        private const val SETTLED_DB = 0.01f

        /** Same idea for the balance trim, where the scale is -1 to 1. */
        private const val SETTLED_BALANCE = 0.0005f

        private const val MIN_Q = 0.05f
        private const val MIN_HZ = 10f

        /** Keeps `tan` away from its pole at Nyquist. */
        private const val MAX_FREQUENCY_FRACTION = 0.45f

        /** Safe noise floor threshold to prevent floating point denormals. */
        private const val DENORMAL_FLOOR = 1e-12f
    }
}
