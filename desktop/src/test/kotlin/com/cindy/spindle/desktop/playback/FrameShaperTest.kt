package com.cindy.spindle.desktop.playback

import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.playback.manualCurve
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class FrameShaperTest {
    private val rate = 48_000

    private fun tone(hz: Double, frames: Int, amplitude: Double): ShortArray =
        ShortArray(frames * 2) { i -> (amplitude * 32767 * sin(2 * PI * hz * (i / 2) / rate)).toInt().toShort() }

    private fun run(input: ShortArray, tuning: AudioEngine.EqualizerTuning, volume: Float = 1f): ShortArray {
        val shaper = FrameShaper(rate, 2)
        val out = ShortArray(input.size)
        val bytes = ByteArray(1920 * 2)
        // Frames the size FFmpeg hands over, as the engine sees them.
        var at = 0
        while (at < input.size) {
            val count = minOf(1920, input.size - at)
            shaper.shape(ShortBuffer.wrap(input, at, count).slice(), count, volume, tuning, bytes)
            for (i in 0 until count) out[at + i] = ((bytes[i * 2].toInt() and 0xFF) or (bytes[i * 2 + 1].toInt() shl 8)).toShort()
            at += count
        }
        return out
    }

    private fun rms(s: ShortArray, from: Int): Double {
        var sum = 0.0
        for (i in from until s.size) sum += s[i].toDouble() * s[i]
        return sqrt(sum / (s.size - from))
    }

    @Test
    fun offPassesSamplesThroughExactly() {
        val input = tone(440.0, rate, 0.5)
        val boost = AudioEngine.EqualizerTuning(false, manualCurve(EqualizerPreset.BASS_BOOST.bands), 0f, true)
        assertContentEquals(input, run(input, boost))
        assertContentEquals(input, run(input, AudioEngine.EqualizerTuning(true, EqCurve.FLAT, 0f, true)))
    }

    @Test
    fun bassBoostRaisesBass() {
        val tuning = AudioEngine.EqualizerTuning(true, manualCurve(EqualizerPreset.BASS_BOOST.bands), 0f, true)
        val bass = tone(40.0, rate, 0.2)
        val voice = tone(1_000.0, rate, 0.2)
        val bassGain = 20 * log10(rms(run(bass, tuning), rate) / rms(bass, rate))
        val voiceGain = 20 * log10(rms(run(voice, tuning), rate) / rms(voice, rate))
        assertTrue(bassGain - voiceGain in 4.0..9.0, "bass ${bassGain}dB, voice ${voiceGain}dB")
    }

    @Test
    fun loudBoostIsLimitedInsteadOfClipping() {
        // A full-scale bass note with every band at +12 dB would clip hard without the limiter.
        val flat = manualCurve(EqualizerPreset.FLAT.bands)
        val curve = EqCurve(FloatArray(flat.gainsDb.size) { 12f }, flat.qs, 0f)
        val out = run(tone(60.0, rate, 0.95), AudioEngine.EqualizerTuning(true, curve, 0f, true))
        val peak = out.drop(rate / 2).maxOf { abs(it.toInt()) }
        assertTrue(peak <= (0.985 * 32768).toInt() + 2, "peak $peak")
    }

    @Test
    fun volumeStillApplies() {
        val input = tone(440.0, rate / 2, 0.5)
        val tuning = AudioEngine.EqualizerTuning(true, manualCurve(EqualizerPreset.VOCAL.bands), 0f, true)
        val full = rms(run(input, tuning, 1f), rate / 4)
        val half = rms(run(input, tuning, 0.5f), rate / 4)
        assertTrue(abs(half / full - 0.5) < 0.02, "ratio ${half / full}")
    }
}
