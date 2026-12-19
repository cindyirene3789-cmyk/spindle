package com.music.bitchord.playback.audio

import com.music.bitchord.data.settings.AppSettings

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
