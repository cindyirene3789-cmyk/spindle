package com.cindy.spindle.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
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

fun main(args: Array<String>) {
    if ("--self-check" in args) runSelfCheck()
    // The shared screens read settings through PlayerPlatform from their first frame.
    val settings = DesktopSettings()
    val player = PlayerController().apply {
        restoreModes(settings.repeatMode.value, settings.shuffle.value)
        setVolume(settings.volume.value)
    }
    val host = DesktopPlayerHost(settings, player)
    PlayerPlatform.install(host)
    com.music.bitchord.ui.AppUi.install(DesktopAppUiHost)

    application {
        val windowState = rememberWindowState(size = DpSize(1280.dp, 840.dp))
        Window(
            onCloseRequest = ::exitApplication,
            title = "Spindle",
            state = windowState,
            icon = androidx.compose.ui.res.painterResource("spindle.png"),
        ) {
            window.minimumSize = java.awt.Dimension(900, 600)
            ControlsMenu(player, settings)
            SpindleTheme { SpindleApp(settings, player, host) }
        }
    }
}

/** The Mac menu bar's Controls menu, with the usual music-app shortcuts. */
@androidx.compose.runtime.Composable
private fun androidx.compose.ui.window.FrameWindowScope.ControlsMenu(player: PlayerController, settings: com.cindy.spindle.desktop.settings.DesktopSettings) {
    val state by player.state.collectAsState()
    val equalizer by settings.equalizer.collectAsState()
    MenuBar {
        Menu("Controls") {
            Item(if (state.isPlaying) "Pause" else "Play", enabled = state.song != null, shortcut = KeyShortcut(Key.P, meta = true), onClick = player::togglePlayPause)
            Item("Next", enabled = state.queue.hasNext, shortcut = KeyShortcut(Key.DirectionRight, meta = true), onClick = player::next)
            Item("Previous", enabled = state.song != null, shortcut = KeyShortcut(Key.DirectionLeft, meta = true), onClick = player::previous)
            Separator()
            CheckboxItem("Shuffle", checked = state.queue.shuffle, shortcut = KeyShortcut(Key.S, meta = true), onCheckedChange = { player.toggleShuffle() })
            Item(
                when (state.queue.repeatMode) {
                    RepeatModes.ONE -> "Loop: this song"
                    RepeatModes.ALL -> "Loop: all"
                    else -> "Loop: off"
                },
                shortcut = KeyShortcut(Key.L, meta = true),
                onClick = player::cycleRepeat,
            )
            Separator()
            CheckboxItem("Equalizer", checked = equalizer.enabled, shortcut = KeyShortcut(Key.E, meta = true), onCheckedChange = settings::setEqualizerEnabled)
            Item("Equalizer Settings…", onClick = { com.cindy.spindle.desktop.ui.DesktopNav.requests.tryEmit(com.cindy.spindle.desktop.ui.Page.Equalizer) })
            Separator()
            Menu("Sleep timer") {
                val off = state.sleepAtMs == null && !state.sleepAfterSong
                RadioButtonItem("Off", selected = off, onClick = { player.setSleepTimer(null) })
                for (minutes in listOf(15, 30, 45, 60, 90)) {
                    RadioButtonItem("$minutes minutes", selected = false, onClick = { player.setSleepTimer(minutes * 60_000L) })
                }
                RadioButtonItem("End of this song", selected = state.sleepAfterSong, onClick = player::setSleepAfterSong)
                state.sleepAtMs?.let { at ->
                    Separator()
                    Item("Pauses at ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))}", enabled = false, onClick = {})
                }
            }
        }
    }
}
