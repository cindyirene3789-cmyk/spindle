package com.music.bitchord.playback

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.PcmBoundary
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * 10-band parametric equaliser, tone controls, pre-amp and left/right balance.
 *
 * ## The layout
 *
 * [EqLayout] fixes the layout of sections. Bands 0 and 9 are shelves (cornered
 * at 60 Hz and 14 kHz); the eight between them are peaking bells. The tone
 * controls (Bass / Treble) share the two shelf sections rather than sitting in
 * series with them, so a curve that touches both adds the two gains together.
 *
 * Balance is an output trim rather than an extra section, and does not run at
 * all for mono files — see [onConfigure].
 *
 * ## Filters and gliding
 *
 * The filtering itself is [EqualizerFilter], shared with the Mac app so both
 * shape sound identically. This class is its Media3 wrapper: the float path
 * ([process]) and the 16-bit path ([queueInput]).
 *
 * ## Overs
 *
 * The make-up only takes back half of a boost ([EqCurve.preampDb]), so the
 * odd peak can land past full scale. On the float path that is left alone
 * here — a later stage may well turn it back down — and caught at the end of
 * the chain by [LoudnessProcessor]'s limiter, which [isShaping] keeps engaged.
 * The 16-bit path has nowhere to keep it, so it runs its own [PeakLimiter].
 */
@UnstableApi
class EqualizerProcessor : BaseAudioProcessor() {

    private val filter = EqualizerFilter()

    /** The 16-bit path's samples as floats, reused between buffers. */
    private var scratch = FloatArray(0)

    private val limiter = PeakLimiter()

    /** Whether peak limiting is engaged when the equaliser is shaping the signal. */
    @Volatile
    var limiterEnabled: Boolean = true

    /**
     * Whether the last float block came out altered. Read by [DspChain] on the
     * audio thread to keep the end-of-chain limiter engaged for as long as
     * this can be pushing peaks past full scale.
     */
    val isShaping: Boolean
        get() = filter.isShaping

    /** See [EqualizerFilter.setTuning]. */
    fun setTuning(enabled: Boolean, curve: EqCurve, balance: Float) =
        filter.setTuning(enabled, curve, balance)

    val isEnabled: Boolean
        get() = filter.isEnabled

    /**
     * Configures the Float32 DSP engine for [sampleRate] and [channelCount].
     */
    fun configure(sampleRate: Int, channelCount: Int) {
        filter.configure(sampleRate, channelCount)
        limiter.configure(sampleRate)
    }

    /**
     * Processes interleaved Float32 audio samples in [block] in-place.
     * Preserves dynamic headroom without clamping to [-1.0f, +1.0f].
     */
    fun process(block: AudioBlock) = filter.process(block.samples, block.frameCount)

    /**
     * 16-bit PCM, any channel count.
     */
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount < 1) {
            Log.w(
                TAG,
                "Equaliser inactive: encoding=${inputAudioFormat.encoding} " +
                    "channels=${inputAudioFormat.channelCount} is not 16-bit PCM",
            )
            return AudioProcessor.AudioFormat.NOT_SET
        }
        configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun onFlush() {
        filter.flush()
        limiter.reset()
    }

    override fun onReset() {
        filter.reset()
        scratch = FloatArray(0)
        limiter.reset()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channelCount = filter.channelCount
        val bytesPerFrame = BYTES_PER_SAMPLE * channelCount
        if (bytesPerFrame == 0) return
        val frameCount = inputBuffer.remaining() / bytesPerFrame
        if (frameCount == 0) return
        val outputBuffer = replaceOutputBuffer(frameCount * bytesPerFrame)

        if (filter.isTransparent) {
            limiter.reset()
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        outputBuffer.order(ByteOrder.nativeOrder())

        val sampleCount = frameCount * channelCount
        if (scratch.size < sampleCount) scratch = FloatArray(sampleCount)
        val invScale = 1.0f / 32768.0f
        for (i in 0 until sampleCount) scratch[i] = inputBuffer.short.toFloat() * invScale

        filter.process(scratch, frameCount)

        for (f in 0 until frameCount) {
            val base = f * channelCount
            var peak = 0f
            for (channel in 0 until channelCount) {
                val magnitude = abs(scratch[base + channel])
                if (magnitude > peak) peak = magnitude
            }
            // Feed 0f when limiter is switched off so PeakLimiter releases smoothly
            // to unity gain without a single-sample click or stale gain on re-enable.
            val gain = limiter.gainFor(if (limiterEnabled) peak else 0f)
            for (channel in 0 until channelCount) {
                outputBuffer.putShort(PcmBoundary.clamp16FromFloat(scratch[base + channel] * gain))
            }
        }
        outputBuffer.flip()
    }

    companion object {
        private const val TAG = "BitChordEqualizer"

        private const val BYTES_PER_SAMPLE = 2
    }
}
