package com.cindy.spindle.desktop.settings

import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.data.settings.MixBlend
import com.music.bitchord.data.settings.MixTransitionView
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.data.settings.SmartAnalysis
import com.music.bitchord.data.settings.TransitionWindow
import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylColorMode
import com.music.bitchord.data.settings.VinylFinish
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.ui.player.PlayerSettingsSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** What is saved between launches. Every field has a default, so older files still load. */
@Serializable
data class SavedSettings(
    val layout: String = NowPlayingLayout.DEFAULT.name,
    val vinylColorMode: String = VinylColorMode.BLACK.name,
    val vinylFinish: String = VinylFinish.PLAIN.name,
    val vinylCustomColor: Int = 0xFF275C79.toInt(),
    val vinylSecondaryColor: Int? = null,
    val cassette: Boolean = false,
    /** Record, Cassette or Reel-to-Reel by name; absent in files from before Reel-to-Reel. */
    val medium: String? = null,
    val cassetteLandscapeFullScreen: Boolean = false,
    val repeatMode: Int = 0,
    val shuffle: Boolean = false,
    val volume: Float = 1f,
    val playerTheme: String = PlayerTheme.DEFAULT.name,
    val lyricsStyle: String = LyricsStyle.DEFAULT.name,
    val syncedLyrics: Boolean = true,
    val lyricsOffsetMs: Int = 0,
    val perSongLyricsOffsets: Map<String, Int> = emptyMap(),
    val hideVolumeBar: Boolean = false,
    val reduceAnimation: Boolean = false,
    val playbackSpeed: Float = 1f,
    val dataSaver: Boolean = false,
    val vinylCrackle: Boolean = false,
    val wakeAlarmEnabled: Boolean = false,
    /** Minutes after midnight, as on the phone. */
    val wakeAlarmMinute: Int = 7 * 60,
    val language: String = "",
    val searchHistory: List<SearchHistoryEntity> = emptyList(),
    val recentlyPlayed: List<Song> = emptyList(),
    val equalizer: EqualizerSettings = EqualizerSettings(),
)

/**
 * The desktop's settings: the [PlayerSettingsSource] the shared player reads,
 * plus the app's own, saved as JSON in the app's data folder (see Platform.appDataDir).
 */
class DesktopSettings(private val file: File = defaultFile()) : PlayerSettingsSource {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private var saved: SavedSettings = load()

    /** Writes the file shortly after a run of quick changes (a slider drag) stops, off the window's thread. */
    private val saver = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "spindle-settings").apply { isDaemon = true } }
    private var pendingSave: ScheduledFuture<*>? = null

    init {
        // Whatever a debounced save was still waiting on is written as the app quits.
        Runtime.getRuntime().addShutdownHook(Thread { if (pendingSave?.cancel(false) == true) save() })
    }

    private val _equalizer = MutableStateFlow(saved.equalizer.normalized())
    val equalizer = _equalizer.asStateFlow()

    private val _layout = MutableStateFlow(enumOr(saved.layout, NowPlayingLayout.DEFAULT))
    val layout = _layout.asStateFlow()
    private val _vinylAppearance = MutableStateFlow(
        VinylAppearance(
            colorMode = enumOr(saved.vinylColorMode, VinylColorMode.BLACK),
            finish = enumOr(saved.vinylFinish, VinylFinish.PLAIN),
            customColor = saved.vinylCustomColor,
            secondaryColor = saved.vinylSecondaryColor,
            medium = com.music.bitchord.data.settings.VinylMedium.fromSaved(saved.medium, saved.cassette),
        ),
    )
    override val vinylAppearance = _vinylAppearance.asStateFlow()
    private val _cassetteLandscapeFullScreen = MutableStateFlow(saved.cassetteLandscapeFullScreen)
    override val cassetteLandscapeFullScreen = _cassetteLandscapeFullScreen.asStateFlow()
    private val _repeatMode = MutableStateFlow(saved.repeatMode)
    val repeatMode = _repeatMode.asStateFlow()
    private val _shuffle = MutableStateFlow(saved.shuffle)
    val shuffle = _shuffle.asStateFlow()
    private val _volume = MutableStateFlow(saved.volume.coerceIn(0f, 1f))
    val volume = _volume.asStateFlow()
    private val _playerTheme = MutableStateFlow(enumOr(saved.playerTheme, PlayerTheme.DEFAULT))
    override val playerTheme = _playerTheme.asStateFlow()
    private val _lyricsStyle = MutableStateFlow(enumOr(saved.lyricsStyle, LyricsStyle.DEFAULT))
    override val lyricsStyle = _lyricsStyle.asStateFlow()
    private val _syncedLyrics = MutableStateFlow(saved.syncedLyrics)
    override val syncedLyrics = _syncedLyrics.asStateFlow()
    private val _lyricsOffsetMs = MutableStateFlow(saved.lyricsOffsetMs)
    override val lyricsOffsetMs = _lyricsOffsetMs.asStateFlow()
    private val _perSongLyricsOffsets = MutableStateFlow(saved.perSongLyricsOffsets)
    override val perSongLyricsOffsets = _perSongLyricsOffsets.asStateFlow()
    private val _hideVolumeBar = MutableStateFlow(saved.hideVolumeBar)
    override val hideVolumeBar = _hideVolumeBar.asStateFlow()
    private val _reduceAnimation = MutableStateFlow(saved.reduceAnimation)
    override val reduceAnimation = _reduceAnimation.asStateFlow()
    private val _playbackSpeed = MutableStateFlow(saved.playbackSpeed.coerceIn(0.5f, 2f))
    val playbackSpeed = _playbackSpeed.asStateFlow()
    private val _dataSaver = MutableStateFlow(saved.dataSaver)
    val dataSaver = _dataSaver.asStateFlow()
    private val _vinylCrackle = MutableStateFlow(saved.vinylCrackle)
    val vinylCrackle = _vinylCrackle.asStateFlow()
    private val _wakeAlarmEnabled = MutableStateFlow(saved.wakeAlarmEnabled)
    val wakeAlarmEnabled = _wakeAlarmEnabled.asStateFlow()
    private val _wakeAlarmMinute = MutableStateFlow(saved.wakeAlarmMinute.coerceIn(0, 24 * 60 - 1))
    val wakeAlarmMinute = _wakeAlarmMinute.asStateFlow()
    private val _language = MutableStateFlow(saved.language)
    val language = _language.asStateFlow()
    private val _searchHistory = MutableStateFlow(saved.searchHistory)
    val searchHistory = _searchHistory.asStateFlow()
    private val _recentlyPlayed = MutableStateFlow(saved.recentlyPlayed)
    val recentlyPlayed = _recentlyPlayed.asStateFlow()

    // What the shared player asks about but the Mac app does not offer: fixed values.
    override val animatedCanvas = MutableStateFlow(false)
    override val audioQualityCellular = MutableStateFlow(AudioQuality.MEDIUM)
    override val audioQualityWifi = MutableStateFlow(AudioQuality.MEDIUM)
    override val canvasOverCellular = MutableStateFlow(false)
    override val fullBleedArtwork = MutableStateFlow(false)
    override val hideSongStatus = MutableStateFlow(false)
    override val showQueueHistory = MutableStateFlow(false)
    override val hideStatusBar = MutableStateFlow(false)
    private val _lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)
    override val lastPlayerScreen = _lastPlayerScreen.asStateFlow()
    override val lyricsBlur = MutableStateFlow(true)
    override val lyricsSourceOrder = MutableStateFlow(LyricsSource.ordered(emptyList()))
    override val meteredConnection = MutableStateFlow<Boolean?>(false)
    override val streamCeilingOverride = MutableStateFlow<AudioQuality?>(null)
    override val prioritizeSpotifyCanvas = MutableStateFlow(false)
    override val reduceDynamicBlur = MutableStateFlow(false)
    override val disableBlendEffects = MutableStateFlow(false)
    override val showNerdStats = MutableStateFlow(false)
    override val smartAnalysis = MutableStateFlow(SmartAnalysis())
    override val automixDetail = MutableStateFlow<String?>(null)
    override val smartFadeEnabled = MutableStateFlow(false)
    override val smartMixInProgress = MutableStateFlow(false)
    override val smartMixBlend = MutableStateFlow<MixBlend?>(null)
    override val smartMixView = MutableStateFlow<MixTransitionView?>(null)
    override val smartMixProgress = MutableStateFlow(0f)
    override val smartMixPreview = MutableStateFlow<MixTransitionView?>(null)
    override val smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)
    override val spotifyCanvasAutoHide = MutableStateFlow(false)
    override val translationLanguage = MutableStateFlow("en")
    override val versionAlignmentInProgress = MutableStateFlow(false)
    override val showListenTogetherButton: StateFlow<Boolean> = MutableStateFlow(false)
    override val listenTogetherAvailable: Boolean get() = false
    override val disableSpotifyCanvas: StateFlow<Boolean> = MutableStateFlow(true)
    override val showBestPart: StateFlow<Boolean> = MutableStateFlow(false)

    override fun setLastPlayerScreen(value: LastPlayerScreen) { _lastPlayerScreen.value = value }

    override fun setLyricsOffsetMs(value: Int) { _lyricsOffsetMs.value = value; save() }

    override fun setLyricsOffsetFor(songId: String, value: Int) {
        _perSongLyricsOffsets.value = if (value == 0) perSongLyricsOffsets.value - songId
        else perSongLyricsOffsets.value + (songId to value)
        save()
    }

    override fun setMixViewOpen(open: Boolean) = Unit

    fun setLayout(value: NowPlayingLayout) { _layout.value = value; save() }
    fun setVinylAppearance(value: VinylAppearance) { _vinylAppearance.value = value; save() }
    fun setCassetteLandscapeFullScreen(value: Boolean) { _cassetteLandscapeFullScreen.value = value; save() }
    fun setRepeatMode(value: Int) { _repeatMode.value = value; save() }
    fun setShuffle(value: Boolean) { _shuffle.value = value; save() }
    fun setVolume(value: Float) { _volume.value = value.coerceIn(0f, 1f); save() }
    fun setPlayerTheme(value: PlayerTheme) { _playerTheme.value = value; save() }
    fun setLyricsStyle(value: LyricsStyle) { _lyricsStyle.value = value; save() }
    fun setSyncedLyrics(value: Boolean) { _syncedLyrics.value = value; save() }
    fun setHideVolumeBar(value: Boolean) { _hideVolumeBar.value = value; save() }
    fun setReduceAnimation(value: Boolean) { _reduceAnimation.value = value; save() }
    fun setPlaybackSpeed(value: Float) { _playbackSpeed.value = value.coerceIn(0.5f, 2f); save() }
    fun setDataSaver(value: Boolean) { _dataSaver.value = value; save() }
    fun setVinylCrackle(value: Boolean) { _vinylCrackle.value = value; save() }
    fun setWakeAlarm(enabled: Boolean, minute: Int = _wakeAlarmMinute.value) {
        _wakeAlarmEnabled.value = enabled
        _wakeAlarmMinute.value = minute.coerceIn(0, 24 * 60 - 1)
        save()
    }
    fun setLanguage(value: String) { _language.value = value; save() }

    private fun updateEqualizer(soon: Boolean = false, change: (EqualizerSettings) -> EqualizerSettings) {
        _equalizer.value = change(_equalizer.value)
        if (soon) saveSoon() else save()
    }

    fun setEqualizerEnabled(value: Boolean) = updateEqualizer { it.copy(enabled = value) }
    fun setEqualizerMode(value: EqualizerMode) = updateEqualizer { it.copy(mode = value.name) }
    fun setEqualizerTone(x: Int, y: Int) = updateEqualizer(soon = true) {
        it.copy(toneX = x.coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS), toneY = y.coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS))
    }
    fun setEqualizerFocused(value: Boolean) = updateEqualizer { it.copy(focused = value) }
    fun setEqualizerBalance(value: Float) = updateEqualizer(soon = true) {
        it.copy(balance = value.takeIf { v -> v.isFinite() }?.coerceIn(-1f, 1f) ?: 0f)
    }
    fun setEqualizerBands(values: List<Float>) = updateEqualizer(soon = true) { it.copy(bands = EqualizerSettings.clampBands(values)) }
    fun setEqualizerPreampDb(value: Float) = updateEqualizer(soon = true) { it.copy(preampDb = EqualizerSettings.clampPreamp(value)) }
    fun setEqualizerAutoPreamp(value: Boolean) = updateEqualizer { it.copy(autoPreamp = value) }
    fun setEqualizerLimiter(value: Boolean) = updateEqualizer { it.copy(limiter = value) }

    /** A built-in curve, as the phone does it: its sliders, preamp back to zero. */
    fun setEqualizerPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        updateEqualizer { it.copy(bands = preset.bands, preampDb = 0f) }
    }

    fun applyCustomEqualizerPreset(id: String) = updateEqualizer { eq ->
        val preset = eq.customPresets.firstOrNull { it.id == id } ?: return@updateEqualizer eq
        eq.copy(bands = preset.bandsDb, preampDb = preset.preampDb)
    }

    /** Saves the current sliders under [name]; the same name (any case) replaces the older one. */
    fun saveCustomEqualizerPreset(name: String): SavedEqualizerPreset? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val eq = _equalizer.value
        val existing = eq.customPresets.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
        val preset = SavedEqualizerPreset(
            id = existing?.id ?: "eq_${System.currentTimeMillis()}_${trimmed.hashCode().toUInt().toString(36)}",
            name = trimmed,
            bandsDb = eq.bands,
            preampDb = eq.preampDb,
        )
        updateEqualizer { it.copy(customPresets = listOf(preset) + it.customPresets.filterNot { p -> p.id == preset.id }) }
        return preset
    }

    fun renameCustomEqualizerPreset(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        updateEqualizer { eq -> eq.copy(customPresets = eq.customPresets.map { if (it.id == id) it.copy(name = trimmed) else it }) }
    }

    fun deleteCustomEqualizerPreset(id: String) = updateEqualizer { eq ->
        eq.copy(customPresets = eq.customPresets.filterNot { it.id == id })
    }

    /** Remembers something opened from Search, newest first, once each. */
    fun addSearch(entry: SearchHistoryEntity) {
        _searchHistory.value = (listOf(entry) + searchHistory.value.filterNot { it.id == entry.id }).take(MAX_HISTORY)
        save()
    }

    fun removeSearch(id: String) { _searchHistory.value = searchHistory.value.filterNot { it.id == id }; save() }
    fun clearSearches() { _searchHistory.value = emptyList(); save() }

    /** Songs played on this computer, newest first, once each. */
    fun addRecentlyPlayed(song: Song) {
        if (recentlyPlayed.value.firstOrNull()?.videoId == song.videoId) return
        _recentlyPlayed.value = (listOf(song) + recentlyPlayed.value.filterNot { it.videoId == song.videoId }).take(MAX_RECENT)
        save()
    }

    fun clearRecentlyPlayed() { _recentlyPlayed.value = emptyList(); save() }

    @Synchronized
    private fun saveSoon() {
        pendingSave?.cancel(false)
        pendingSave = saver.schedule({ save() }, SAVE_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    @Synchronized
    private fun save() {
        pendingSave?.cancel(false)
        pendingSave = null
        val v = vinylAppearance.value
        saved = SavedSettings(
            layout = layout.value.name,
            vinylColorMode = v.colorMode.name,
            vinylFinish = v.finish.name,
            vinylCustomColor = v.customColor,
            vinylSecondaryColor = v.secondaryColor,
            cassette = v.cassette,
            medium = v.medium.name,
            cassetteLandscapeFullScreen = cassetteLandscapeFullScreen.value,
            repeatMode = repeatMode.value,
            shuffle = shuffle.value,
            volume = volume.value,
            playerTheme = playerTheme.value.name,
            lyricsStyle = lyricsStyle.value.name,
            syncedLyrics = syncedLyrics.value,
            lyricsOffsetMs = lyricsOffsetMs.value,
            perSongLyricsOffsets = perSongLyricsOffsets.value,
            hideVolumeBar = hideVolumeBar.value,
            reduceAnimation = reduceAnimation.value,
            playbackSpeed = playbackSpeed.value,
            dataSaver = dataSaver.value,
            vinylCrackle = vinylCrackle.value,
            wakeAlarmEnabled = wakeAlarmEnabled.value,
            wakeAlarmMinute = wakeAlarmMinute.value,
            language = language.value,
            searchHistory = searchHistory.value,
            recentlyPlayed = recentlyPlayed.value,
            equalizer = equalizer.value,
        )
        runCatching {
            file.parentFile?.mkdirs()
            // Written beside and moved over, so a crash mid-write never leaves half a file.
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(json.encodeToString(SavedSettings.serializer(), saved))
            if (!temp.renameTo(file)) { file.delete(); temp.renameTo(file) }
        }.onFailure { System.err.println("Spindle: couldn't save settings to $file: ${it.message}") }
    }

    private fun load(): SavedSettings = runCatching {
        if (file.isFile) json.decodeFromString(SavedSettings.serializer(), file.readText()) else SavedSettings()
    }.getOrElse { SavedSettings() }

    companion object {
        private const val MAX_HISTORY = 30
        private const val MAX_RECENT = 200
        private const val SAVE_DELAY_MS = 400L

        fun appDataDir(): File = com.cindy.spindle.desktop.Platform.appDataDir()

        fun defaultFile(): File = File(appDataDir(), "settings.json")

        private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: fallback
    }
}
