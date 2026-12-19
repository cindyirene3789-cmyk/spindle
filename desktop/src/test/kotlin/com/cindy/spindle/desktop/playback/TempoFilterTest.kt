package com.cindy.spindle.desktop.playback

import org.bytedeco.javacv.Frame
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

class TempoFilterTest {
    /** Two seconds of a 440 Hz tone, in 1024-frame chunks, as the grabber hands them over. */
    private fun outputFrames(speed: Float): Int {
        val rate = AudioEngine.SAMPLE_RATE
        val filter = AudioEngine.tempoFilter(speed)
        var out = 0
        try {
            var t = 0
            while (t < rate * 2) {
                val n = minOf(1024, rate * 2 - t)
                val buf = ShortBuffer.allocate(n * 2)
                for (i in 0 until n) {
                    val v = (sin(2 * PI * 440 * (t + i) / rate) * 8000).toInt().toShort()
                    buf.put(v); buf.put(v)
                }
                buf.flip()
                val frame = Frame().apply { sampleRate = rate; audioChannels = 2; samples = arrayOf(buf) }
                filter.push(frame)
                while (true) {
                    val pulled = filter.pullSamples() ?: break
                    out += (pulled.samples[0] as ShortBuffer).remaining() / 2
                }
                t += n
            }
        } finally {
            filter.close()
        }
        return out
    }

    @Test
    fun doubleSpeedHalvesTheSound() {
        val frames = outputFrames(2f)
        // About one second of output; the filter keeps a little back at the end.
        assertTrue(abs(frames - AudioEngine.SAMPLE_RATE) < AudioEngine.SAMPLE_RATE / 10, "got $frames frames")
    }

    @Test
    fun halfSpeedDoublesTheSound() {
        val frames = outputFrames(0.5f)
        assertTrue(abs(frames - AudioEngine.SAMPLE_RATE * 4) < AudioEngine.SAMPLE_RATE / 2, "got $frames frames")
    }
}
