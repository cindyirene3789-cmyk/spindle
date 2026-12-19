package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.cindy.spindle.desktop.download.DesktopDownloads
import com.cindy.spindle.desktop.download.DownloadProgress
import com.cindy.spindle.desktop.download.SavedCollection
import com.music.bitchord.data.model.Song

/**
 * The album or playlist page's Download button. It reads "Download", then
 * "Downloading 3 of 12" while songs save, then "Downloaded", which offers
 * Remove download. Songs that failed are tried again by pressing Download.
 */
@Composable
internal fun CollectionDownloadButton(songs: List<Song>, collection: SavedCollection) {
    val downloads = DesktopDownloads.shared
    val saved by downloads.saved.collectAsState()
    val progress by downloads.progress.collectAsState()
    val savedCount = songs.count { it.videoId in saved }
    val busy = songs.any { progress[it.videoId] == DownloadProgress.Queued || progress[it.videoId] is DownloadProgress.Running }
    val failed = songs.count { progress[it.videoId] == DownloadProgress.Failed }
    val collections by downloads.collections.collectAsState()
    val recorded = collections.any { it.id == collection.id }
    var menu by remember { mutableStateOf(false) }
    when {
        busy && recorded -> Box {
            OutlinedButton(onClick = { menu = true }) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Downloading $savedCount of ${songs.size}")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Cancel download") }, onClick = { menu = false; downloads.removeCollection(collection.id) })
            }
        }
        // Downloaded only once this album or playlist itself was downloaded, so Remove has something to remove.
        recorded && songs.isNotEmpty() && savedCount == songs.size -> Box {
            OutlinedButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.DownloadDone, null); Spacer(Modifier.width(6.dp)); Text("Downloaded")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Remove download") }, onClick = { menu = false; downloads.removeCollection(collection.id) })
            }
        }
        else -> OutlinedButton(onClick = { downloads.download(songs, collection) }) {
            Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(6.dp))
            Text(if (failed > 0) "Retry download" else "Download")
        }
    }
}

/** The small mark beside a song in a list: downloaded, or on its way. */
@Composable
internal fun SongDownloadMark(videoId: String) {
    val saved by DesktopDownloads.shared.saved.collectAsState()
    val progress by DesktopDownloads.shared.progress.collectAsState()
    when (val p = progress[videoId]) {
        is DownloadProgress.Running -> CircularProgressIndicator(progress = { p.fraction }, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        DownloadProgress.Queued -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        else -> if (videoId in saved) {
            Icon(Icons.Rounded.DownloadDone, contentDescription = "Downloaded", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

/** Library's Downloads section: the saved albums and playlists, and every saved song. */
internal fun LazyListScope.downloadsSection(actions: AppActions, saved: Int, collections: List<SavedCollection>) {
    if (saved == 0 && collections.isEmpty()) return
    item(key = "downloads") {
        Text("Downloads", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(collections, key = { it.id }) { c ->
                Column(Modifier.width(160.dp).clip(RoundedCornerShape(10.dp)).clickable { actions.open(Page.Downloaded(c.id)) }) {
                    AsyncImage(
                        model = c.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(160.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C1C1E)),
                    )
                    Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                    Text(
                        "${if (c.album) "Album" else "Playlist"} · ${songCount(c.videoIds.size)}",
                        maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(8.dp)).clickable { actions.open(Page.Downloaded(null)) }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Rounded.DownloadDone, contentDescription = null)
            Text("All downloaded songs", modifier = Modifier.weight(1f))
            Text("$saved", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(32.dp))
    }
}

/**
 * A downloaded album or playlist, or every downloaded song: read from the
 * downloads list alone, so it opens and plays with no internet.
 */
@Composable
internal fun DownloadedPage(page: Page.Downloaded, actions: AppActions, currentSong: Song?, isPlaying: Boolean) {
    val downloads = DesktopDownloads.shared
    val saved by downloads.saved.collectAsState()
    val collections by downloads.collections.collectAsState()
    val collection = page.collectionId?.let { id -> collections.firstOrNull { it.id == id } }
    // Opened for an album or playlist that has since been removed: say so, rather than turning into another list.
    val removed = page.collectionId != null && collection == null
    val songs = when {
        removed -> emptyList()
        collection != null -> collection.videoIds.mapNotNull { saved[it]?.song }
        else -> saved.values.map { it.song }.sortedBy { it.title.lowercase() }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 64.dp, bottom = 32.dp)) {
        item {
            Text(if (removed) "Download removed" else collection?.title ?: "Downloaded songs", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (removed) "It's no longer on this ${com.cindy.spindle.desktop.Platform.deviceName}." else "${songCount(songs.size)} on this ${com.cindy.spindle.desktop.Platform.deviceName} · plays without internet",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            if (songs.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { actions.play(songs, 0) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play") }
                    OutlinedButton(onClick = { actions.play(songs.shuffled(), 0) }) {
                        Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle")
                    }
                    if (collection != null) {
                        TextButton(onClick = { downloads.removeCollection(collection.id) }) { Text("Remove download") }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
        if (songs.isEmpty() && !removed) {
            item {
                Column(Modifier.fillMaxWidth().height(200.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No downloaded songs here", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("Open an album or playlist and press Download to keep it on this computer.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // A playlist can hold the same song twice, so the position is part of the key.
        itemsIndexed(songs, key = { i, s -> "${s.videoId}#$i" }) { index, song ->
            SongRow(song, index + 1, playing = currentSong?.videoId == song.videoId && isPlaying, actions) { actions.play(songs, index) }
        }
    }
}

private fun songCount(n: Int) = if (n == 1) "1 song" else "$n songs"
