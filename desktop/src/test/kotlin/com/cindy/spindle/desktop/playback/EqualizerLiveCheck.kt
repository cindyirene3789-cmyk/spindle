package com.cindy.spindle.desktop.playback

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.playback.manualCurve
import kotlinx.coroutines.runBlocking
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FrameGrabber
import org.junit.Assume.assumeTrue
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A real song through exactly what the Mac plays ([FrameShaper]), with the equaliser off
 * and on Bass boost, measuring how loud the bass and the rest come out. Live network:
 * runs only with -PuiTour=<folder>.
 */
class EqualizerLiveCheck {

    @Test
    fun bassBoostRaisesTheBassOfARealSong(): Unit = runBlocking<Unit> {
        assumeTrue(System.getProperty("spindle.uiTour").orEmpty().isNotBlank())
        val song = YtMusicRepository.searchPage("Silent Night Mariah Carey", SearchFilter.entries.first()).getOrThrow().rows
            .firstNotNullOf { (it as? SearchResult.TopTrack)?.song ?: (it as? SearchResult.Track)?.song }
        val url = StreamResolver.resolve(song.videoId)
        val headers = StreamResolver.mediaHeadersFor(url)
        val grabber = FFmpegFrameGrabber(url).apply {
            if (headers.isNotEmpty()) setOption("headers", headers.entries.joinToString("") { "${it.key}: ${it.value}\r\n" })
            sampleMode = FrameGrabber.SampleMode.SHORT
            audioChannels = AudioEngine.CHANNELS
            sampleRate = AudioEngine.SAMPLE_RATE
            start()
        }
        // 20 s from a minute in, where the song is playing in full.
        grabber.setAudioTimestamp(60_000_000)
        val decoded = ShortArray(AudioEngine.SAMPLE_RATE * 2 * 20)
        var filled = 0
        while (filled < decoded.size) {
            val buf = grabber.grabSamples()?.samples?.firstOrNull() as? ShortBuffer ?: break
            val n = minOf(buf.remaining(), decoded.size - filled)
            buf.get(decoded, filled, n)
            filled += n
        }
        grabber.stop(); grabber.release()
        assertTrue(filled > decoded.size / 2, "decoded only $filled samples")

        fun play(tuning: AudioEngine.EqualizerTuning): ShortArray {
            val shaper = FrameShaper(AudioEngine.SAMPLE_RATE, AudioEngine.CHANNELS)
            val out = ShortArray(filled)
            val bytes = ByteArray(4096 * 2)
            var at = 0
            while (at < filled) {
                val count = minOf(4096, filled - at)
                shaper.shape(ShortBuffer.wrap(decoded, at, count).slice(), count, 1f, tuning, bytes)
                for (i in 0 until count) out[at + i] = ((bytes[i * 2].toInt() and 0xFF) or (bytes[i * 2 + 1].toInt() shl 8)).toShort()
                at += count
            }
            return out
        }

        /** Level below ~80 Hz and above ~2 kHz on the left channel, each through four one-pole stages so little leaks in. */
        fun bands(s: ShortArray): Pair<Double, Double> {
            val rate = AudioEngine.SAMPLE_RATE.toDouble()
            val lowCoef = 1 - exp(-2 * PI * 80 / rate)
            val highCoef = 1 - exp(-2 * PI * 2_000 / rate)
            val low = DoubleArray(4); val hp = DoubleArray(4)
            var lowSum = 0.0; var highSum = 0.0
            for (f in 0 until s.size / 2) {
                var x = s[f * 2].toDouble()
                var l = x
                for (i in 0..3) { low[i] += lowCoef * (l - low[i]); l = low[i] }
                for (i in 0..3) { hp[i] += highCoef * (x - hp[i]); x -= hp[i] }
                lowSum += l * l; highSum += x * x
            }
            val n = s.size / 2.0
            return sqrt(lowSum / n) to sqrt(highSum / n)
        }

        val (offLow, offHigh) = bands(play(AudioEngine.EqualizerTuning(false, manualCurve(EqualizerPreset.FLAT.bands), 0f, true)))
        val boost = manualCurve(EqualizerPreset.BASS_BOOST.bands)
        val (onLow, onHigh) = bands(play(AudioEngine.EqualizerTuning(true, boost, 0f, true)))
        val lowGain = 20 * log10(onLow / offLow)
        val highGain = 20 * log10(onHigh / offHigh)
        println("EQ live: ${song.title}, bass ${"%.1f".format(lowGain)} dB, above 2 kHz ${"%.1f".format(highGain)} dB (preamp ${"%.1f".format(boost.preampDb)} dB)")
        assertTrue(lowGain - highGain > 3.0, "bass rose $lowGain dB vs $highGain dB above 2 kHz")
    }
}
