package com.cindy.spindle.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import com.music.bitchord.ui.player.RepeatModes
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.cindy.spindle.desktop.ui.SpindleApp
import com.cindy.spindle.desktop.ui.SpindleTheme
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_equalizer
import com.music.bitchord.sharedui.resources.desktop_equalizer_settings
import com.music.bitchord.sharedui.resources.desktop_loop_all
import com.music.bitchord.sharedui.resources.desktop_loop_off
import com.music.bitchord.sharedui.resources.desktop_loop_one
import com.music.bitchord.sharedui.resources.desktop_menu_controls
import com.music.bitchord.sharedui.resources.desktop_off
import com.music.bitchord.sharedui.resources.desktop_pauses_at
import com.music.bitchord.sharedui.resources.desktop_playback_speed
import com.music.bitchord.sharedui.resources.desktop_shuffle
import com.music.bitchord.sharedui.resources.desktop_sleep_end_of_song
import com.music.bitchord.sharedui.resources.desktop_sleep_minutes
import com.music.bitchord.sharedui.resources.desktop_sleep_timer
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.widget_next
import com.music.bitchord.sharedui.resources.widget_previous
import org.jetbrains.compose.resources.stringResource
import java.util.Locale

/** The locale for App language [tag]: "" follows the system the app started under, else "en" or "fil". */
internal fun localeFor(tag: String, system: Locale): Locale =
    if (tag.isBlank()) system else Locale.forLanguageTag(tag)

/**
 * Applies App language before [content] is composed, and composes [content] afresh when it
 * changes, so every string is read again in the new language.
 */
@androidx.compose.runtime.Composable
internal fun WithAppLanguage(language: String, system: Locale, content: @androidx.compose.runtime.Composable () -> Unit) {
    remember(language) { Locale.setDefault(localeFor(language, system)) }
    key(language) { content() }
}

fun main(args: Array<String>) {
    // Read before anything changes it, so App language's System choice can go back to it.
    val systemLocale = Locale.getDefault()
    if ("--self-check" in args) runSelfCheck()
    // The shared screens read settings through PlayerPlatform from their first frame.
    val settings = DesktopSettings()
    // Compose resources pick their strings by the JVM's default locale.
    Locale.setDefault(localeFor(settings.language.value, systemLocale))
    var shownLanguage: String? = null
    val player = PlayerController().apply {
        restoreModes(settings.repeatMode.value, settings.shuffle.value)
        setVolume(settings.volume.value)
    }
    val host = DesktopPlayerHost(settings, player)
    com.cindy.spindle.desktop.playback.WakeTimer(settings, player).start()
    PlayerPlatform.install(host)
    com.music.bitchord.ui.AppUi.install(DesktopAppUiHost)

    application {
        val windowState = rememberWindowState(size = DpSize(1280.dp, 840.dp))
        val language by settings.language.collectAsState()
        val switchedLanguage = remember(language) {
            (shownLanguage != null && shownLanguage != language).also { shownLanguage = language }
        }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Spindle",
            state = windowState,
            icon = androidx.compose.ui.res.painterResource("spindle.png"),
        ) {
            window.minimumSize = java.awt.Dimension(900, 600)
            // After a change of language the window reopens on Settings, where it was changed.
            WithAppLanguage(language, systemLocale) {
                ControlsMenu(player, settings)
                SpindleTheme {
                    SpindleApp(settings, player, host, startPage = if (switchedLanguage) com.cindy.spindle.desktop.ui.Page.Settings else com.cindy.spindle.desktop.ui.Page.Home)
                }
            }
        }
    }
}

/** The Controls menu (the Mac menu bar, or the window's own menu on Windows), with the usual music-app shortcuts. */
@androidx.compose.runtime.Composable
private fun androidx.compose.ui.window.FrameWindowScope.ControlsMenu(player: PlayerController, settings: com.cindy.spindle.desktop.settings.DesktopSettings) {
    val state by player.state.collectAsState()
    val equalizer by settings.equalizer.collectAsState()
    val speed by settings.playbackSpeed.collectAsState()
    MenuBar {
        Menu(stringResource(Res.string.desktop_menu_controls)) {
            Item(stringResource(if (state.isPlaying) Res.string.pause else Res.string.play), enabled = state.song != null, shortcut = Platform.shortcut(Key.P), onClick = player::togglePlayPause)
            Item(stringResource(Res.string.widget_next), enabled = state.queue.hasNext, shortcut = Platform.shortcut(Key.DirectionRight), onClick = player::next)
            Item(stringResource(Res.string.widget_previous), enabled = state.song != null, shortcut = Platform.shortcut(Key.DirectionLeft), onClick = player::previous)
            Separator()
            CheckboxItem(stringResource(Res.string.desktop_shuffle), checked = state.queue.shuffle, shortcut = Platform.shortcut(Key.S), onCheckedChange = { player.toggleShuffle() })
            Item(
                stringResource(
                    when (state.queue.repeatMode) {
                        RepeatModes.ONE -> Res.string.desktop_loop_one
                        RepeatModes.ALL -> Res.string.desktop_loop_all
                        else -> Res.string.desktop_loop_off
                    },
                ),
                shortcut = Platform.shortcut(Key.L),
                onClick = player::cycleRepeat,
            )
            Separator()
            CheckboxItem(stringResource(Res.string.desktop_equalizer), checked = equalizer.enabled, shortcut = Platform.shortcut(Key.E), onCheckedChange = settings::setEqualizerEnabled)
            Item(stringResource(Res.string.desktop_equalizer_settings), onClick = { com.cindy.spindle.desktop.ui.DesktopNav.requests.tryEmit(com.cindy.spindle.desktop.ui.Page.Equalizer) })
            Separator()
            Menu(stringResource(Res.string.desktop_playback_speed)) {
                for (step in 0..((com.music.bitchord.data.settings.PlaybackSpeeds.MAX - com.music.bitchord.data.settings.PlaybackSpeeds.MIN) / 0.25f).toInt()) {
                    val value = com.music.bitchord.data.settings.PlaybackSpeeds.MIN + step * 0.25f
                    RadioButtonItem(
                        com.music.bitchord.data.settings.PlaybackSpeeds.label(value),
                        selected = kotlin.math.abs(speed - value) < 0.01f,
                        onClick = { settings.setPlaybackSpeed(value) },
                    )
                }
            }
            Menu(stringResource(Res.string.desktop_sleep_timer)) {
                val off = state.sleepAtMs == null && !state.sleepAfterSong
                RadioButtonItem(stringResource(Res.string.desktop_off), selected = off, onClick = { player.setSleepTimer(null) })
                for (minutes in listOf(15, 30, 45, 60, 90)) {
                    RadioButtonItem(stringResource(Res.string.desktop_sleep_minutes, minutes), selected = false, onClick = { player.setSleepTimer(minutes * 60_000L) })
                }
                RadioButtonItem(stringResource(Res.string.desktop_sleep_end_of_song), selected = state.sleepAfterSong, onClick = player::setSleepAfterSong)
                state.sleepAtMs?.let { at ->
                    Separator()
                    Item(stringResource(Res.string.desktop_pauses_at, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))), enabled = false, onClick = {})
                }
            }
        }
    }
}
