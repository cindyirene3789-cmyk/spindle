package com.cindy.spindle.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.AudioOutputDevice
import com.music.bitchord.ui.player.AudioOutputKind
import com.music.bitchord.ui.player.CanvasVideoSpec
import com.music.bitchord.ui.player.LyricsRomanizationResult
import com.music.bitchord.ui.player.LyricsTranslationResult
import com.music.bitchord.ui.player.OutputFormatUi
import com.music.bitchord.ui.player.PartyUi
import com.music.bitchord.ui.player.PlayerHost
import com.music.bitchord.ui.player.SystemVolume
import dev.chrisbanes.haze.HazeState
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_sound_output_hint
import com.music.bitchord.sharedui.resources.desktop_this_device
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the shared player screens ask of the platform, answered for the Mac. The
 * phone-only parts (Spotify canvas videos, USB output, Cast, Listen Together)
 * report themselves unavailable, so the shared screens hide them.
 */
class DesktopPlayerHost(
    override val settings: DesktopSettings,
    private val player: PlayerController,
) : PlayerHost {

    private val _message = MutableStateFlow<String?>(null)
    /** The latest notice to show at the bottom of the window. */
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    override fun showMessage(message: String) { _message.value = message }

    override fun cachedCanvas(song: Song): CanvasArtwork? = null
    override suspend fun canvasFor(song: Song): CanvasArtwork? = null

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = Unit

    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? = song?.thumbnailUrl

    /** The app's own volume, saved with the settings; the Mac's volume keys still work on top. */
    override val volume: SystemVolume = object : SystemVolume {
        override val level: StateFlow<Float> = settings.volume
        override fun set(level: Float) {
            settings.setVolume(level)
            player.setVolume(level)
        }
        override fun refresh() = Unit
    }

    /** One output, the Mac itself: macOS decides which speakers or headphones that means. */
    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> {
        val name = stringResource(Res.string.desktop_this_device, Platform.deviceName)
        return androidx.compose.runtime.remember(name) {
            listOf(AudioOutputDevice(id = 0, name = name, kind = AudioOutputKind.OTHER, isActive = true))
        }
    }

    /** macOS picks the output (Sound settings or the menu bar); the app follows it. */
    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit {
        val hint = stringResource(Res.string.desktop_sound_output_hint)
        return { showMessage(hint) }
    }

    override fun selectAudioOutput(id: Int?) = Unit

    override val outputFormat: StateFlow<OutputFormatUi> = MutableStateFlow(OutputFormatUi(summary = "48 kHz · Stereo"))

    override val party: StateFlow<PartyUi> = MutableStateFlow(PartyUi())

    override suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsTranslationResult = LyricsTranslationResult.Unavailable

    override suspend fun romanizeLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsRomanizationResult = LyricsRomanizationResult.Unavailable

    @Composable
    override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) {
        // No phone audio pipeline on the Mac; close straight away if anything asks for it.
        androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }
    }
}
