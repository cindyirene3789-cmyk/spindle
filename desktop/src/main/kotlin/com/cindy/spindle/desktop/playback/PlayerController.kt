package com.cindy.spindle.desktop.playback

import com.cindy.spindle.desktop.download.DesktopDownloads
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_error_offline
import com.music.bitchord.sharedui.resources.desktop_error_play
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource

/** Why a song stopped, shown to the listener in their language as [message]. */
enum class PlaybackError(val message: StringResource) {
    OFFLINE(Res.string.desktop_error_offline),
    UNPLAYABLE(Res.string.desktop_error_play),
}

/** Everything the screens show about playback, as one value. */
data class PlayerState(
    val queue: PlaybackQueue = PlaybackQueue(),
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val durationMs: Long = 0L,
    val error: PlaybackError? = null,
    /** When the sleep timer pauses playback, as a System.currentTimeMillis() time; null when off. */
    val sleepAtMs: Long? = null,
    /** The sleep timer waits for the current song to finish instead of a time. */
    val sleepAfterSong: Boolean = false,
) {
    val song: Song? get() = queue.current
}

/**
 * The desktop's playback service: owns the queue, turns a song into a stream
 * through the same [StreamResolver] the phone uses, and drives [AudioEngine].
 */
class PlayerController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    /** The downloaded file for a song, if there is one; it plays instead of the stream. */
    private val savedFile: (String) -> java.io.File? = { DesktopDownloads.shared.fileFor(it) },
) : AudioEngine.Listener {

    private val engine = AudioEngine(this)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** The shared player reads its scrubber from this, updated ten times a second. */
    val position = PlaybackPosition()

    // Written from the audio thread's callbacks and from the window, so every reader sees the latest.
    @Volatile private var session = 0L
    private var loadJob: Job? = null
    /** The song already given its one retry; a failing stream must not retry forever. */
    @Volatile private var retriedSongId: String? = null

    /** Where to show the playhead while a song loads, before the engine has a position of its own. */
    @Volatile private var heldPositionMs: Long? = null

    /**
     * Copies the playhead into [position]. The window calls this on its own thread a few
     * times a second: the screens read [position] while drawing, so it is written there too.
     */
    fun reportPosition() {
        val s = _state.value
        val advancing = s.isPlaying && !s.isLoading && engine.isPlaying
        val ms = when {
            s.song == null -> 0L
            else -> heldPositionMs ?: engine.positionMs
        }
        position.report(ms, isPlaying = advancing, advancing = advancing)
    }

    fun playSongs(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        _state.update { it.copy(queue = it.queue.withSongs(songs, startIndex)) }
        startCurrent(playWhenReady = true)
    }

    private var sleepJob: Job? = null

    /** Pauses after [durationMs]; null turns the timer off. */
    fun setSleepTimer(durationMs: Long?) {
        sleepJob?.cancel()
        if (durationMs == null) {
            _state.update { it.copy(sleepAtMs = null, sleepAfterSong = false) }
            return
        }
        val at = System.currentTimeMillis() + durationMs
        _state.update { it.copy(sleepAtMs = at, sleepAfterSong = false) }
        sleepJob = scope.launch {
            kotlinx.coroutines.delay(durationMs)
            sleepNow()
        }
    }

    /** Pauses when the current song ends, whatever Loop is set to. */
    fun setSleepAfterSong() {
        sleepJob?.cancel()
        _state.update { it.copy(sleepAtMs = null, sleepAfterSong = true) }
    }

    private fun sleepNow() {
        if (_state.value.isPlaying) engine.pause()
        _state.update { it.copy(isPlaying = false, sleepAtMs = null, sleepAfterSong = false) }
    }

    fun togglePlayPause() {
        val s = _state.value
        when {
            s.song == null -> return
            s.isPlaying -> { engine.pause(); _state.update { it.copy(isPlaying = false) } }
            session == 0L || s.error != null -> startCurrent(playWhenReady = true, startMs = heldPositionMs ?: engine.positionMs)
            else -> { engine.play(); _state.update { it.copy(isPlaying = true) } }
        }
    }

    fun next() = move(_state.value.queue.skipNext())

    /** Past the first few seconds, Previous restarts the song, as on the phone. */
    fun previous() {
        if (engine.positionMs > RESTART_THRESHOLD_MS) seekTo(0) else move(_state.value.queue.skipPrevious())
    }

    fun jumpTo(playPosition: Int) = move(_state.value.queue.jumpTo(playPosition))

    fun seekTo(ms: Long) {
        engine.seekTo(ms)
        position.report(ms)
    }

    fun seekFraction(fraction: Float) {
        val d = _state.value.durationMs
        if (d > 0) seekTo((d * fraction.coerceIn(0f, 1f)).toLong())
    }

    /** Loop and Shuffle as they were saved, before anything is queued. */
    fun restoreModes(repeatMode: Int, shuffle: Boolean) =
        _state.update { it.copy(queue = it.queue.copy(repeatMode = repeatMode, shuffle = shuffle)) }

    fun cycleRepeat() = _state.update { it.copy(queue = it.queue.cycleRepeat()) }

    fun toggleShuffle() = _state.update { it.copy(queue = it.queue.toggleShuffle()) }

    fun playNext(song: Song) = _state.update { it.copy(queue = it.queue.playNext(song)) }.also { startIfIdle() }

    fun addToQueue(song: Song) = _state.update { it.copy(queue = it.queue.addToEnd(song)) }.also { startIfIdle() }

    fun removeFromQueue(playPosition: Int) = _state.update { it.copy(queue = it.queue.removeAt(playPosition)) }

    fun moveInQueue(from: Int, to: Int) = _state.update { it.copy(queue = it.queue.move(from, to)) }

    fun clearQueue() {
        engine.stop()
        session = 0L
        _state.update { PlayerState(queue = PlaybackQueue(repeatMode = it.queue.repeatMode, shuffle = it.queue.shuffle)) }
    }

    fun setVolume(level: Float) = engine.setVolume(level)

    fun setEqualizer(tuning: AudioEngine.EqualizerTuning) = engine.setEqualizer(tuning)
    fun setSpeed(speed: Float) = engine.setSpeed(speed)
    fun setCrackle(on: Boolean) = engine.setCrackle(on)

    val equalizerTuning: AudioEngine.EqualizerTuning get() = engine.equalizerTuning

    private fun startIfIdle() {
        if (session == 0L && _state.value.song != null) startCurrent(playWhenReady = false)
    }

    private fun move(target: PlaybackQueue) {
        val before = _state.value.queue
        if (target == before && target.position == before.position && session != 0L) return
        _state.update { it.copy(queue = target) }
        startCurrent(playWhenReady = true)
    }

    // The window and the audio thread (a song ending) can both start a song; one at a time.
    @Synchronized
    private fun startCurrent(playWhenReady: Boolean, startMs: Long = 0L, useSaved: Boolean = true) {
        val song = _state.value.song ?: return
        loadJob?.cancel()
        engine.stop()
        heldPositionMs = startMs
        _state.update { it.copy(isLoading = true, isPlaying = playWhenReady, durationMs = 0L, error = null) }
        loadJob = scope.launch {
            try {
                // A downloaded song plays from its file, with or without internet.
                val saved = if (useSaved) savedFile(song.videoId) else null
                val url = saved?.absolutePath ?: withContext(Dispatchers.IO) { StreamResolver.resolve(song.videoId) }
                val headers = if (saved != null) emptyMap() else StreamResolver.mediaHeadersFor(url)
                if (_state.value.song?.videoId != song.videoId) return@launch
                session = engine.load(url, headers, startMs, playWhenReady)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _state.update { it.copy(isLoading = false, isPlaying = false, error = friendlyError(t)) }
            }
        }
    }

    override fun onReady(session: Long, durationMs: Long) {
        if (session != this.session) return
        heldPositionMs = null
        _state.update { it.copy(isLoading = false, durationMs = durationMs) }
    }

    override fun onEnded(session: Long) {
        if (session != this.session) return
        if (_state.value.sleepAfterSong) {
            // Move on to the next song, but wait there, paused, for the morning.
            val after = _state.value.queue.afterCompletion()
            this.session = 0L
            heldPositionMs = 0L
            _state.update { it.copy(queue = after ?: it.queue, isPlaying = false, sleepAfterSong = false) }
            return
        }
        val after = _state.value.queue.afterCompletion()
        if (after == null) {
            this.session = 0L
            heldPositionMs = 0L
            _state.update { it.copy(isPlaying = false) }
        } else {
            _state.update { it.copy(queue = after) }
            startCurrent(playWhenReady = true)
        }
    }

    override fun onError(session: Long, error: Throwable) {
        if (session != this.session) return
        val songId = _state.value.song?.videoId
        System.err.println("Spindle: playback error on $songId: ${error::class.simpleName}: ${error.message}")
        // A stream link can expire mid-song. Ask for a fresh one once, from where it stopped.
        if (songId != null && retriedSongId != songId) {
            retriedSongId = songId
            // A saved file that won't play is retried from the internet; a stream with a fresh link.
            if (savedFile(songId) == null) StreamResolver.onSessionChanged()
            startCurrent(playWhenReady = _state.value.isPlaying, startMs = engine.positionMs, useSaved = false)
            return
        }
        this.session = 0L
        _state.update { it.copy(isLoading = false, isPlaying = false, error = friendlyError(error)) }
    }

    private fun friendlyError(t: Throwable): PlaybackError =
        if (t is java.net.UnknownHostException || t.cause is java.net.UnknownHostException) PlaybackError.OFFLINE else PlaybackError.UNPLAYABLE

    companion object {
        private const val RESTART_THRESHOLD_MS = 3_000L
    }
}
