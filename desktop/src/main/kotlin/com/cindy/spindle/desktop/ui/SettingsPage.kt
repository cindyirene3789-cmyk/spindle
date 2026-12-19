package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.bitchord.alarm.WakeTimes
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.PlaybackSpeeds
import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.cancel
import com.music.bitchord.sharedui.resources.desktop_about_license
import com.music.bitchord.sharedui.resources.desktop_app_language
import com.music.bitchord.sharedui.resources.desktop_app_language_subtitle
import com.music.bitchord.sharedui.resources.desktop_cassette_full_screen
import com.music.bitchord.sharedui.resources.desktop_cassette_full_screen_subtitle
import com.music.bitchord.sharedui.resources.desktop_hide_volume_bar
import com.music.bitchord.sharedui.resources.desktop_hide_volume_bar_subtitle
import com.music.bitchord.sharedui.resources.desktop_language_english
import com.music.bitchord.sharedui.resources.desktop_language_filipino
import com.music.bitchord.sharedui.resources.desktop_language_system
import com.music.bitchord.sharedui.resources.desktop_layout_cassette
import com.music.bitchord.sharedui.resources.desktop_layout_reel
import com.music.bitchord.sharedui.resources.vinyl_medium_cd
import com.music.bitchord.sharedui.resources.vinyl_medium_open_reel
import com.music.bitchord.sharedui.resources.desktop_playback_speed
import com.music.bitchord.sharedui.resources.desktop_reduce_animation
import com.music.bitchord.sharedui.resources.desktop_reduce_animation_subtitle
import com.music.bitchord.sharedui.resources.desktop_set
import com.music.bitchord.sharedui.resources.desktop_settings
import com.music.bitchord.sharedui.resources.desktop_settings_about
import com.music.bitchord.sharedui.resources.desktop_settings_player
import com.music.bitchord.sharedui.resources.desktop_speed_subtitle
import com.music.bitchord.sharedui.resources.desktop_spindle_for
import com.music.bitchord.sharedui.resources.desktop_synced_lyrics
import com.music.bitchord.sharedui.resources.desktop_synced_lyrics_subtitle
import com.music.bitchord.sharedui.resources.desktop_vinyl_crackle
import com.music.bitchord.sharedui.resources.desktop_vinyl_crackle_subtitle
import com.music.bitchord.sharedui.resources.desktop_wake_off_subtitle
import com.music.bitchord.sharedui.resources.desktop_wake_on_subtitle
import com.music.bitchord.sharedui.resources.desktop_wake_time
import com.music.bitchord.sharedui.resources.desktop_wake_up
import com.music.bitchord.sharedui.resources.layout_default
import com.music.bitchord.sharedui.resources.layout_poster
import com.music.bitchord.sharedui.resources.layout_vinyl
import com.music.bitchord.sharedui.resources.now_playing_layout
import com.music.bitchord.sharedui.resources.open_lyrics
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsPage(settings: DesktopSettings) {
    val layout by settings.layout.collectAsState()
    val vinyl by settings.vinylAppearance.collectAsState()
    val synced by settings.syncedLyrics.collectAsState()
    val hideVolume by settings.hideVolumeBar.collectAsState()
    val reduceAnimation by settings.reduceAnimation.collectAsState()
    val fullScreenCassette by settings.cassetteLandscapeFullScreen.collectAsState()
    val speed by settings.playbackSpeed.collectAsState()
    val crackle by settings.vinylCrackle.collectAsState()
    val wakeOn by settings.wakeAlarmEnabled.collectAsState()
    val wakeMinute by settings.wakeAlarmMinute.collectAsState()
    val language by settings.language.collectAsState()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 40.dp, vertical = 32.dp)) {
        item {
            Text(stringResource(Res.string.desktop_settings), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(28.dp))
            Section(stringResource(Res.string.desktop_settings_player))
            Text(stringResource(Res.string.now_playing_layout), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayoutChip(stringResource(layoutLabel(NowPlayingLayout.DEFAULT)), layout == NowPlayingLayout.DEFAULT) { settings.setLayout(NowPlayingLayout.DEFAULT) }
                for ((label, medium) in listOf(Res.string.layout_vinyl to VinylMedium.RECORD, Res.string.desktop_layout_cassette to VinylMedium.CASSETTE, Res.string.desktop_layout_reel to VinylMedium.REEL, Res.string.vinyl_medium_cd to VinylMedium.CD, Res.string.vinyl_medium_open_reel to VinylMedium.OPEN_REEL)) {
                    LayoutChip(stringResource(label), layout == NowPlayingLayout.VINYL && vinyl.medium == medium) {
                        settings.setLayout(NowPlayingLayout.VINYL); settings.setVinylAppearance(vinyl.copy(medium = medium))
                    }
                }
                NowPlayingLayout.entries.filter { it != NowPlayingLayout.DEFAULT && it != NowPlayingLayout.VINYL }.forEach { other ->
                    LayoutChip(stringResource(layoutLabel(other)), layout == other) { settings.setLayout(other) }
                }
            }
            Spacer(Modifier.height(12.dp))
            SpeedRow(speed, settings::setPlaybackSpeed)
            ToggleRow(stringResource(Res.string.desktop_vinyl_crackle), stringResource(Res.string.desktop_vinyl_crackle_subtitle), crackle, settings::setVinylCrackle)
            WakeRow(wakeOn, wakeMinute, settings::setWakeAlarm)
            ToggleRow(stringResource(Res.string.desktop_cassette_full_screen), stringResource(Res.string.desktop_cassette_full_screen_subtitle), fullScreenCassette, settings::setCassetteLandscapeFullScreen)
            ToggleRow(stringResource(Res.string.desktop_hide_volume_bar), stringResource(Res.string.desktop_hide_volume_bar_subtitle), hideVolume, settings::setHideVolumeBar)
            ToggleRow(stringResource(Res.string.desktop_reduce_animation), stringResource(Res.string.desktop_reduce_animation_subtitle), reduceAnimation, settings::setReduceAnimation)
            Spacer(Modifier.height(24.dp))
            Section(stringResource(Res.string.open_lyrics))
            ToggleRow(stringResource(Res.string.desktop_synced_lyrics), stringResource(Res.string.desktop_synced_lyrics_subtitle), synced, settings::setSyncedLyrics)
            Spacer(Modifier.height(24.dp))
            Section(stringResource(Res.string.desktop_app_language))
            LanguageRow(language, settings::setLanguage)
            Spacer(Modifier.height(24.dp))
            Section(stringResource(Res.string.desktop_settings_about))
            Text(stringResource(Res.string.desktop_spindle_for, com.cindy.spindle.desktop.Platform.systemName), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(Res.string.desktop_about_license),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun layoutLabel(layout: NowPlayingLayout): StringResource = when (layout) {
    NowPlayingLayout.DEFAULT -> Res.string.layout_default
    NowPlayingLayout.VINYL -> Res.string.layout_vinyl
    NowPlayingLayout.POSTER -> Res.string.layout_poster
}

/** App language: Spindle's own words follow the system, or stay in English or Filipino. Saved as "", "en" or "fil". */
@Composable
private fun LanguageRow(language: String, onChange: (String) -> Unit) {
    Text(stringResource(Res.string.desktop_app_language_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((tag, label) in listOf("" to Res.string.desktop_language_system, "en" to Res.string.desktop_language_english, "fil" to Res.string.desktop_language_filipino)) {
            LayoutChip(stringResource(label), language == tag) { if (language != tag) onChange(tag) }
        }
    }
}

@Composable
internal fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 16.dp))
}

/** Wake up to music: a switch, and the time when it is on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WakeRow(on: Boolean, minute: Int, onChange: (Boolean, Int) -> Unit) {
    val is24 = remember {
        (java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT) as? java.text.SimpleDateFormat)?.toPattern()?.contains('H') == true
    }
    val time = WakeTimes.label(minute, is24)
    var picking by remember { mutableStateOf(false) }
    ToggleRow(
        stringResource(Res.string.desktop_wake_up),
        if (on) stringResource(Res.string.desktop_wake_on_subtitle, time)
        else stringResource(Res.string.desktop_wake_off_subtitle),
        on,
        { onChange(it, minute) },
    )
    if (on) {
        OutlinedButton(onClick = { picking = true }, modifier = Modifier.padding(bottom = 10.dp)) { Text(stringResource(Res.string.desktop_wake_time, time)) }
    }
    if (picking) {
        val state = rememberTimePickerState(initialHour = minute / 60, initialMinute = minute % 60, is24Hour = is24)
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(Res.string.desktop_wake_up)) },
            text = { TimeInput(state) },
            confirmButton = {
                TextButton(onClick = { onChange(true, state.hour * 60 + state.minute); picking = false }) { Text(stringResource(Res.string.desktop_set)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

/** Playback speed, 0.5x to 2x in quarter steps like the phone; the pitch stays the same. */
@Composable
private fun SpeedRow(speed: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.desktop_playback_speed), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(Res.string.desktop_speed_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(PlaybackSpeeds.label(speed), style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value = speed,
            onValueChange = { onChange(PlaybackSpeeds.snap(it)) },
            valueRange = PlaybackSpeeds.MIN..PlaybackSpeeds.MAX,
            steps = PlaybackSpeeds.STEPS,
            modifier = Modifier.widthIn(max = 420.dp),
        )
    }
}

@Composable
private fun LayoutChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
internal fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            // The default "off" track is nearly black, invisible on this background.
            colors = SwitchDefaults.colors(
                uncheckedTrackColor = Color(0xFF3A3A3C),
                uncheckedThumbColor = Color(0xFFAEAEB2),
                uncheckedBorderColor = Color(0xFF636366),
            ),
        )
    }
}
