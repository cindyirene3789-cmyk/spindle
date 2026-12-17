package com.music.bitchord.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

/** Measures what the shared equaliser does to real tones, not just that it runs. */
class EqualizerFilterTest {

    private val rate = 48_000

    private fun stereoSine(hz: Double, seconds: Double, amplitude: Float = 0.25f): FloatArray {
        val frames = (rate * seconds).toInt()
        return FloatArray(frames * 2) { i ->
            (amplitude * sin(2 * PI * hz * (i / 2) / rate)).toFloat()
        }
    }

    private fun rms(samples: FloatArray, fromFrame: Int): Double {
        var sum = 0.0
        var n = 0
        for (i in fromFrame * 2 until samples.size) { sum += samples[i] * samples[i]; n++ }
        return sqrt(sum / n)
    }

    /** Level change in dB a tuning applies to a steady tone, measured after it settles. */
    private fun gainDb(curve: EqCurve, hz: Double): Double {
        val input = stereoSine(hz, 1.0)
        val output = input.copyOf()
        val filter = EqualizerFilter().apply {
            setTuning(enabled = true, curve = curve, balance = 0f)
            configure(rate, 2)
        }
        filter.process(output, output.size / 2)
        return 20 * log10(rms(output, rate / 2) / rms(input, rate / 2))
    }

    @Test
    fun offLeavesSamplesUntouched() {
        val input = stereoSine(440.0, 0.2)
        val output = input.copyOf()
        val filter = EqualizerFilter().apply {
            setTuning(enabled = false, curve = manualCurve(EqualizerPreset.BASS_BOOST.bands), balance = 0f)
            configure(rate, 2)
        }
        filter.process(output, output.size / 2)
        assertContentEquals(input, output)
        assertTrue(filter.isTransparent)
    }

    @Test
    fun flatLeavesSamplesUntouched() {
        val input = stereoSine(440.0, 0.2)
        val output = input.copyOf()
        val filter = EqualizerFilter().apply {
            setTuning(enabled = true, curve = manualCurve(EqualizerPreset.FLAT.bands), balance = 0f)
            configure(rate, 2)
        }
        filter.process(output, output.size / 2)
        assertContentEquals(input, output)
    }

    @Test
    fun bassBoostRaisesBassAndNotVoices() {
        val curve = manualCurve(EqualizerPreset.BASS_BOOST.bands)
        val bass = gainDb(curve, 40.0)
        val voice = gainDb(curve, 1_000.0)
        // 1 kHz sits on the flat part of the curve, so it moves only by the make-up preamp.
        assertTrue(abs(voice - curve.preampDb) < 0.5, "1 kHz moved $voice dB, preamp is ${curve.preampDb}")
        assertTrue(bass - voice in 4.0..9.0, "40 Hz rose ${bass - voice} dB above 1 kHz")
    }

    @Test
    fun recommendedLiftsBassAndAirAndDipsLowMids() {
        val curve = manualCurve(EqualizerPreset.RECOMMENDED.bands)
        val bass = gainDb(curve, 40.0)
        val lowMid = gainDb(curve, 500.0) // slider centres: 500 Hz and 6 kHz
        val air = gainDb(curve, 6_000.0)
        assertTrue(bass > lowMid + 2, "bass $bass vs low mids $lowMid")
        assertTrue(air > lowMid + 1, "air $air vs low mids $lowMid")
    }

    @Test
    fun switchingPresetMidSongDoesNotClick() {
        val samples = stereoSine(100.0, 1.0)
        val filter = EqualizerFilter().apply {
            setTuning(enabled = true, curve = manualCurve(EqualizerPreset.FLAT.bands), balance = 0f)
            configure(rate, 2)
        }
        val half = samples.size / 4 // frames
        val first = samples.copyOfRange(0, half * 2)
        filter.process(first, half)
        filter.setTuning(enabled = true, curve = manualCurve(EqualizerPreset.BASS_BOOST.bands), balance = 0f)
        val second = samples.copyOfRange(half * 2, samples.size)
        filter.process(second, second.size / 2)
        val out = first + second

        fun maxStep(from: Int, to: Int): Float {
            var m = 0f
            for (f in from + 1 until to) m = maxOf(m, abs(out[f * 2] - out[(f - 1) * 2]))
            return m
        }
        val frames = out.size / 2
        val settled = maxStep(frames - rate / 4, frames)
        val around = maxStep(half - 10, half + rate / 10)
        assertTrue(around <= settled * 1.2f, "step $around around the switch vs $settled settled")
    }

    @Test
    fun balanceTurnsOneSideDown() {
        val samples = stereoSine(440.0, 0.5)
        EqualizerFilter().apply {
            setTuning(enabled = true, curve = EqCurve.FLAT, balance = -1f)
            configure(rate, 2)
        }.process(samples, samples.size / 2)
        var left = 0.0; var right = 0.0
        for (f in rate / 4 until samples.size / 2) { left += abs(samples[f * 2]); right += abs(samples[f * 2 + 1]) }
        assertTrue(right < left * 0.01, "right $right left $left")
    }
}
