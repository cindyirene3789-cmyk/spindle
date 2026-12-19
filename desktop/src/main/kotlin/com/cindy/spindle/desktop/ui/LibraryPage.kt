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
import com.cindy.spindle.desktop.download.DesktopDownloads
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.clear
import com.music.bitchord.sharedui.resources.desktop_nothing_played_yet
import com.music.bitchord.sharedui.resources.desktop_recent_empty_hint
import com.music.bitchord.sharedui.resources.desktop_recently_played_on
import com.music.bitchord.sharedui.resources.library
import org.jetbrains.compose.resources.stringResource

/** Downloads and songs played on this computer. Saved on this computer only, no account needed. */
@Composable
fun LibraryPage(settings: DesktopSettings, actions: AppActions, currentSong: Song?, isPlaying: Boolean) {
    val recent by settings.recentlyPlayed.collectAsState()
    val saved by DesktopDownloads.shared.saved.collectAsState()
    val collections by DesktopDownloads.shared.collections.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 40.dp, vertical = 32.dp)) {
        item {
            Text(stringResource(Res.string.library), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(24.dp))
        }
        downloadsSection(actions, saved.size, collections)
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.desktop_recently_played_on, com.cindy.spindle.desktop.Platform.deviceName),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                if (recent.isNotEmpty()) TextButton(onClick = settings::clearRecentlyPlayed) { Text(stringResource(Res.string.clear)) }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (recent.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().height(240.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(Res.string.desktop_nothing_played_yet), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(Res.string.desktop_recent_empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        itemsIndexed(recent, key = { _, s -> s.videoId }) { index, song ->
            SongRow(song, null, playing = currentSong?.videoId == song.videoId && isPlaying, actions) { actions.play(recent, index) }
        }
    }
}
