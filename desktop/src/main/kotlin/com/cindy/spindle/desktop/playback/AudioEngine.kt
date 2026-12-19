package com.cindy.spindle.desktop.playback

import com.music.bitchord.playback.EqCurve
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameFilter
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import org.bytedeco.javacv.FFmpegLogCallback
import org.bytedeco.javacv.FrameGrabber
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.withLock

/**
 * Plays one stream at a time: FFmpeg decodes it to 48 kHz stereo 16-bit PCM on a
 * worker thread, and Java Sound sends that to the Mac's current output. Commands
 * (pause, seek, volume) are picked up by the worker between decoded frames, so a
 * call never blocks on the network.
 */
class AudioEngine(private val listener: Listener) {

    interface Listener {
        fun onReady(session: Long, durationMs: Long)
        fun onEnded(session: Long)
        fun onError(session: Long, error: Throwable)
    }

    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private val sessions = AtomicLong(0)

    @Volatile private var activeSession = 0L
    @Volatile private var playing = false
    @Volatile private var pendingSeekMs: Long? = null
    @Volatile private var gain = 1f
    @Volatile private var positionBaseMs = 0L
    @Volatile private var lineFrameAtBase = 0L
    @Volatile private var line: SourceDataLine? = null
    @Volatile private var speed = 1f
    @Volatile private var crackle = false

    /** The equaliser as the listener set it; each playing stream picks up a change at its next frame. */
    class EqualizerTuning(val enabled: Boolean, val curve: EqCurve, val balance: Float, val limiter: Boolean) {
        companion object { val OFF = EqualizerTuning(false, EqCurve.FLAT, 0f, true) }
    }
    @Volatile private var equalizer = EqualizerTuning.OFF
    @Volatile var durationMs = 0L
        private set

    /** Where playback is, from what the output has actually played. */
    val positionMs: Long
        get() {
            val l = line ?: return positionBaseMs
            val played = (l.longFramePosition - lineFrameAtBase).coerceAtLeast(0)
            // At 2x, each second the speakers play covers two seconds of the song.
            return positionBaseMs + (played * 1000 * speed / SAMPLE_RATE).toLong()
        }

    val isPlaying: Boolean get() = playing

    init {
        avutil.av_log_set_level(avutil.AV_LOG_ERROR)
        FFmpegLogCallback.setLevel(avutil.AV_LOG_ERROR)
    }

    /** Starts a new stream; any earlier one stops. Returns the session id events carry. */
    fun load(url: String, headers: Map<String, String>, startMs: Long, playWhenReady: Boolean): Long {
        val session = sessions.incrementAndGet()
        lock.withLock {
            activeSession = session
            playing = playWhenReady
            pendingSeekMs = null
            positionBaseMs = startMs
            durationMs = 0L
            wake.signalAll()
        }
        Thread({ run(session, url, headers, startMs) }, "spindle-audio-$session").apply {
            isDaemon = true
            start()
        }
        return session
    }

    fun play() = lock.withLock { playing = true; wake.signalAll() }

    fun pause() = lock.withLock { playing = false; wake.signalAll() }

    fun seekTo(ms: Long) = lock.withLock {
        pendingSeekMs = ms.coerceAtLeast(0)
        // Reported straight away, so the scrubber does not jump back while FFmpeg seeks.
        positionBaseMs = ms.coerceAtLeast(0)
        lineFrameAtBase = line?.longFramePosition ?: 0L
        wake.signalAll()
    }

    fun setEqualizer(tuning: EqualizerTuning) { equalizer = tuning }

    /** A soft record crackle under the music, picked up at the next frame. */
    fun setCrackle(on: Boolean) { crackle = on }

    /** 0.5 to 2, pitch kept; the playing stream picks it up at its next frame. */
    fun setSpeed(value: Float) = lock.withLock {
        val next = value.coerceIn(MIN_SPEED, MAX_SPEED)
        if (next == speed) return@withLock
        // What has played so far keeps the speed it played at.
        line?.let { l ->
            positionBaseMs = positionMs
            lineFrameAtBase = l.longFramePosition
        }
        speed = next
    }

    /** What the next decoded frame will be shaped with. */
    val equalizerTuning: EqualizerTuning get() = equalizer

    /** 0..1 on a perceptual curve, applied to the samples. */
    fun setVolume(level: Float) {
        val l = level.coerceIn(0f, 1f)
        gain = l * l * l
    }

    fun stop() = lock.withLock {
        activeSession = sessions.incrementAndGet()
        playing = false
        wake.signalAll()
    }

    private fun isCurrent(session: Long) = activeSession == session

    private fun run(session: Long, url: String, headers: Map<String, String>, startMs: Long) {
        var grabber: FFmpegFrameGrabber? = null
        var output: SourceDataLine? = null
        var tempo: FFmpegFrameFilter? = null
        var tempoSpeed = 1f
        try {
            grabber = FFmpegFrameGrabber(url).apply {
                if (headers.isNotEmpty()) {
                    setOption("headers", headers.entries.joinToString("") { "${it.key}: ${it.value}\r\n" })
                }
                setOption("reconnect", "1")
                setOption("reconnect_streamed", "1")
                setOption("reconnect_delay_max", "5")
                sampleMode = FrameGrabber.SampleMode.SHORT
                audioChannels = CHANNELS
                sampleRate = SAMPLE_RATE
                start()
            }
            if (!isCurrent(session)) return
            if (startMs > 0) grabber.setAudioTimestamp(startMs * 1000)
            durationMs = grabber.lengthInTime / 1000
            val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, CHANNELS, true, false)
            output = AudioSystem.getSourceDataLine(format).apply { open(format, BUFFER_BYTES) }
            lock.withLock {
                line = output
                lineFrameAtBase = output.longFramePosition
                positionBaseMs = startMs
            }
            listener.onReady(session, durationMs)

            var bytes = ByteArray(0)
            // Per stream, so a stream still winding down never shares filter state with the next.
            val shaper = FrameShaper(SAMPLE_RATE, CHANNELS)
            while (isCurrent(session)) {
                // Pause: stop the line where it is and sleep until a command arrives.
                lock.withLock {
                    while (isCurrent(session) && !playing && pendingSeekMs == null) {
                        if (output.isRunning) output.stop()
                        wake.await()
                    }
                }
                if (!isCurrent(session)) break
                pendingSeekMs?.let { target ->
                    pendingSeekMs = null
                    output.stop()
                    output.flush()
                    grabber.setAudioTimestamp(target * 1000)
                    shaper.flush()
                    // The speed filter holds audio from before the seek: start it afresh.
                    tempo?.let { runCatching { it.close() } }
                    tempo = null
                    tempoSpeed = 1f
                    lock.withLock {
                        positionBaseMs = target
                        lineFrameAtBase = output.longFramePosition
                    }
                    if (!playing) return@let
                }
                if (!playing) continue
                if (!output.isRunning) output.start()

                val frame = grabber.grabSamples()
                if (frame == null) {
                    output.drain()
                    if (isCurrent(session)) listener.onEnded(session)
                    break
                }
                val wanted = speed
                if (wanted != tempoSpeed) {
                    tempo?.let { runCatching { it.close() } }
                    tempo = if (wanted == 1f) null else runCatching { tempoFilter(wanted) }
                        .onFailure { System.err.println("Spindle: playback speed unavailable, playing at 1x: ${it.message}") }
                        .getOrNull()
                    // Without the filter the song plays at normal speed rather than not at all.
                    if (tempo == null && wanted != 1f) setSpeed(1f)
                    tempoSpeed = speed
                }
                val filter = tempo
                if (filter == null) {
                    bytes = write(frame, output, shaper, bytes, session)
                } else {
                    filter.push(frame)
                    while (true) bytes = write(filter.pullSamples() ?: break, output, shaper, bytes, session)
                }
            }
        } catch (t: Throwable) {
            if (isCurrent(session)) listener.onError(session, t)
        } finally {
            lock.withLock { if (line === output) line = null }
            runCatching { tempo?.close() }
            runCatching { output?.stop(); output?.close() }
            runCatching { grabber?.stop(); grabber?.release() }
        }
    }

    /** Shapes one decoded frame and sends it to the speakers; returns the (maybe grown) byte buffer. */
    private fun write(frame: Frame, output: SourceDataLine, shaper: FrameShaper, buffer: ByteArray, session: Long): ByteArray {
        val samples = frame.samples?.firstOrNull() as? ShortBuffer ?: return buffer
        val count = samples.remaining()
        val bytes = if (buffer.size < count * 2) ByteArray(count * 2) else buffer
        shaper.shape(samples, count, gain, equalizer, bytes, crackle)
        // A seek or new song while this frame was decoding: drop it.
        if (!isCurrent(session) || pendingSeekMs != null) return bytes
        output.write(bytes, 0, count * 2)
        return bytes
    }

    companion object {
        /** FFmpeg's atempo: faster or slower without changing the pitch. */
        internal fun tempoFilter(speed: Float): FFmpegFrameFilter =
            FFmpegFrameFilter("atempo=$speed", CHANNELS).apply {
                sampleFormat = avutil.AV_SAMPLE_FMT_S16
                sampleRate = SAMPLE_RATE
                start()
            }

        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 2f
        const val SAMPLE_RATE = 48_000
        const val CHANNELS = 2
        /** About 250 ms: short enough that pause and seek feel immediate. */
        private const val BUFFER_BYTES = SAMPLE_RATE * CHANNELS * 2 / 4
    }
}
