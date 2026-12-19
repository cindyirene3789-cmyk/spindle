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
import androidx.compose.material3.FilterChip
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
import com.music.bitchord.data.settings.VinylMedium

@Composable
fun SettingsPage(settings: DesktopSettings) {
    val layout by settings.layout.collectAsState()
    val vinyl by settings.vinylAppearance.collectAsState()
    val synced by settings.syncedLyrics.collectAsState()
    val hideVolume by settings.hideVolumeBar.collectAsState()
    val reduceAnimation by settings.reduceAnimation.collectAsState()
    val fullScreenCassette by settings.cassetteLandscapeFullScreen.collectAsState()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 40.dp, vertical = 32.dp)) {
        item {
            Text("Settings", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(28.dp))
            Section("Player")
            Text("Now Playing layout", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayoutChip("Default", layout == NowPlayingLayout.DEFAULT) { settings.setLayout(NowPlayingLayout.DEFAULT) }
                for ((label, medium) in listOf("Vinyl" to VinylMedium.RECORD, "Cassette" to VinylMedium.CASSETTE, "Reel-to-Reel" to VinylMedium.REEL)) {
                    LayoutChip(label, layout == NowPlayingLayout.VINYL && vinyl.medium == medium) {
                        settings.setLayout(NowPlayingLayout.VINYL); settings.setVinylAppearance(vinyl.copy(medium = medium))
                    }
                }
                NowPlayingLayout.entries.filter { it != NowPlayingLayout.DEFAULT && it != NowPlayingLayout.VINYL }.forEach { other ->
                    LayoutChip(other.name.lowercase().replaceFirstChar { it.uppercase() }, layout == other) { settings.setLayout(other) }
                }
            }
            Spacer(Modifier.height(12.dp))
            ToggleRow("Full-screen cassette in a wide window", "The cassette fills the player when the window is wider than tall.", fullScreenCassette, settings::setCassetteLandscapeFullScreen)
            ToggleRow("Hide the volume bar", "Hides the volume slider on the player screen.", hideVolume, settings::setHideVolumeBar)
            ToggleRow("Reduce animation", "Fewer moving effects on the player.", reduceAnimation, settings::setReduceAnimation)
            Spacer(Modifier.height(24.dp))
            Section("Lyrics")
            ToggleRow("Synced lyrics", "Lyrics follow the song line by line when timing is available.", synced, settings::setSyncedLyrics)
            Spacer(Modifier.height(24.dp))
            Section("About")
            Text("Spindle for ${com.cindy.spindle.desktop.Platform.systemName}", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Free and open source under the GNU GPL v3. Spindle is a fork of ReChord; see the project page for full credits.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
internal fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 16.dp))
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
