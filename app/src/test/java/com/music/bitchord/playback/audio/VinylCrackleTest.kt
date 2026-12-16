package com.music.bitchord.playback.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class VinylCrackleTest {
    private fun stereoBlock(frames: Int, value: Float): AudioBlock =
        AudioBlock(channelCount = 2, capacityFrames = frames).apply {
            reset(frames)
            for (i in 0 until sampleCount) samples[i] = value
        }

    @Test
    fun offLeavesTheMusicUntouched() {
        val crackle = VinylCrackle(isEnabled = { false }).apply { configure(48_000, 2) }
        val block = stereoBlock(4_800, 0.25f)
        val before = block.samples.copyOf()
        crackle.process(block)
        assertArrayEquals(before, block.samples, 0f)
    }

    @Test
    fun onAddsCrackleThatStaysQuiet() {
        val crackle = VinylCrackle(isEnabled = { true }).apply { configure(48_000, 2) }
        val block = stereoBlock(48_000, 0f)
        crackle.process(block)
        val peak = block.samples.maxOf { abs(it) }
        assertTrue("some crackle is added", peak > 0f)
        // Well under the music: the loudest pop stays below about -24 dBFS.
        assertTrue("peak $peak stays quiet", peak < 0.07f)
    }

    @Test
    fun popsComeAFewTimesASecond() {
        val gen = CrackleGenerator(seed = 42L).apply { configure(48_000) }
        var pops = 0
        var last = 0f
        repeat(48_000 * 20) {
            val s = gen.next()
            // A pop starts as a jump far bigger than the hiss can make.
            if (abs(s - last) > 0.012f) pops++
            last = s
        }
        val perSecond = pops / 20f
        assertTrue("pops per second was $perSecond", perSecond in 2f..14f)
    }
}
