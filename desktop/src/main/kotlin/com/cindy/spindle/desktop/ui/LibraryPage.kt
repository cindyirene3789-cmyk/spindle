package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.model.Song

/** Songs played on this computer. Saved on this computer only, no account needed. */
@Composable
fun LibraryPage(settings: DesktopSettings, actions: AppActions, currentSong: Song?, isPlaying: Boolean) {
    val recent by settings.recentlyPlayed.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 40.dp, vertical = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Library", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text("Recently played on this ${com.cindy.spindle.desktop.Platform.deviceName}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (recent.isNotEmpty()) TextButton(onClick = settings::clearRecentlyPlayed) { Text("Clear") }
            }
            Spacer(Modifier.height(24.dp))
        }
        if (recent.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().height(240.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Nothing played yet", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("Songs you play show up here, newest first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        itemsIndexed(recent, key = { _, s -> s.videoId }) { index, song ->
            SongRow(song, null, playing = currentSong?.videoId == song.videoId && isPlaying, actions) { actions.play(recent, index) }
        }
    }
}
