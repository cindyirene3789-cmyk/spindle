package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.music.bitchord.data.playlist.VinylSides
import androidx.compose.material.icons.rounded.Share
import com.cindy.spindle.desktop.share.DesktopShare
import com.cindy.spindle.desktop.share.ShareItem
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import androidx.compose.ui.unit.DpSize
import com.music.bitchord.ui.screens.CrateDiggingContent
import com.cindy.spindle.desktop.download.SavedCollection
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.add_to_queue
import com.music.bitchord.sharedui.resources.crate_dig
import com.music.bitchord.sharedui.resources.desktop_album_dot
import com.music.bitchord.sharedui.resources.desktop_crate_digging_title
import com.music.bitchord.sharedui.resources.desktop_nothing_here_yet
import com.music.bitchord.sharedui.resources.desktop_playing
import com.music.bitchord.sharedui.resources.desktop_playlist_dot
import com.music.bitchord.sharedui.resources.desktop_remove_download
import com.music.bitchord.sharedui.resources.desktop_shuffle
import com.music.bitchord.sharedui.resources.desktop_side_a
import com.music.bitchord.sharedui.resources.desktop_side_b
import com.music.bitchord.sharedui.resources.desktop_try_again
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.play_next
import com.music.bitchord.sharedui.resources.queue_download
import com.music.bitchord.sharedui.resources.share
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** An album, playlist or artist page, as one value whichever it is. */
data class BrowseContent(
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val songs: List<Song>,
    val shelves: List<HomeShelf> = emptyList(),
    val round: Boolean = false,
)

private val browseStates = HashMap<String, MutableStateFlow<UiState<BrowseContent>>>()

private fun browseState(page: Page.Browse) = synchronized(browseStates) {
    browseStates.getOrPut(page.browseId) {
        MutableStateFlow<UiState<BrowseContent>>(UiState.Loading).also { loadBrowse(page, it) }
    }
}

private fun loadBrowse(page: Page.Browse, flow: MutableStateFlow<UiState<BrowseContent>>) = pageScope.launch {
    flow.value = UiState.Loading
    val result = if (page.type == BrowseType.ARTIST) {
        YtMusicRepository.artistPage(page.browseId).map { a ->
            BrowseContent(
                title = a.name ?: page.title,
                subtitle = listOfNotNull(a.monthlyListenerCount, a.subscriberCountText).joinToString(" · "),
                thumbnailUrl = a.thumbnailUrl ?: page.thumbnailUrl,
                songs = a.songs,
                shelves = a.sections,
                round = true,
            )
        }
    } else {
        // Every song, not just the first page, so Play and Shuffle cover the whole album or playlist.
        YtMusicRepository.allSongs(page.browseId).map { songs ->
            BrowseContent(
                title = page.title,
                subtitle = when (page.type) {
                    BrowseType.ALBUM -> getString(Res.string.desktop_album_dot, songs.firstOrNull()?.artist.orEmpty())
                    else -> getString(Res.string.desktop_playlist_dot, songCountText(songs.size))
                },
                thumbnailUrl = page.thumbnailUrl ?: songs.firstOrNull()?.thumbnailUrl,
                songs = songs,
            )
        }
    }
    result
        .onSuccess { flow.value = UiState.Success(it) }
        .onFailure { flow.value = UiState.Error(friendlyLoadError(it)) }
}

@Composable
fun BrowsePage(page: Page.Browse, actions: AppActions, currentSong: Song?, isPlaying: Boolean) {
    val flow = browseState(page)
    val state by flow.collectAsState()
    when (val s = state) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> ErrorState(s.message) { loadBrowse(page, flow) }
        is UiState.Success -> BrowseBody(
            s.data, actions, currentSong, isPlaying,
            // Albums and playlists can be downloaded whole; an artist page is not one list to keep.
            download = if (page.type == BrowseType.ARTIST) null else SavedCollection(
                id = page.browseId,
                title = s.data.title,
                thumbnailUrl = s.data.thumbnailUrl,
                album = page.type == BrowseType.ALBUM,
                videoIds = s.data.songs.map { it.videoId },
            ),
        )
    }
}

@Composable
internal fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text(stringResource(Res.string.desktop_try_again)) }
    }
}

@Composable
private fun BrowseBody(content: BrowseContent, actions: AppActions, currentSong: Song?, isPlaying: Boolean, download: SavedCollection?) {
    var digging by remember(content.title) { mutableStateOf(false) }
    if (digging) {
        // Crate digging in a window of its own, the same screen as the phone's.
        DialogWindow(
            onCloseRequest = { digging = false },
            state = rememberDialogState(size = DpSize(460.dp, 760.dp)),
            title = stringResource(Res.string.desktop_crate_digging_title, content.title),
        ) {
            CrateDiggingContent(
                songs = content.songs,
                onPreview = { song -> actions.play(listOf(song), 0) },
                onPlayKept = { kept -> actions.play(kept, 0) },
                onDismiss = { digging = false },
            )
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 64.dp, bottom = 32.dp)) {
        item {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                AsyncImage(
                    model = content.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(220.dp).clip(if (content.round) CircleShape else RoundedCornerShape(12.dp))
                        .background(Color(0xFF1C1C1E)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(content.title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (content.subtitle.isNotBlank()) {
                        Text(content.subtitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (content.songs.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { actions.play(content.songs, 0) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(stringResource(Res.string.play))
                            }
                            OutlinedButton(onClick = { actions.play(content.songs.shuffled(), 0) }) {
                                Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text(stringResource(Res.string.desktop_shuffle))
                            }
                            if (download != null) CollectionDownloadButton(content.songs, download)
                            if (download != null) {
                                OutlinedButton(onClick = {
                                    DesktopShare.open(ShareItem.collection(download.id, content.title, content.subtitle, content.thumbnailUrl))
                                }) {
                                    Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(6.dp)); Text(stringResource(Res.string.share))
                                }
                            }
                        }
                        // Like a record: each side about half the running time, as on the phone.
                        if (VinylSides.hasSides(content.songs)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(onClick = { actions.play(VinylSides.sideA(content.songs), 0) }) { Text(stringResource(Res.string.desktop_side_a)) }
                                OutlinedButton(onClick = { actions.play(VinylSides.sideB(content.songs), 0) }) { Text(stringResource(Res.string.desktop_side_b)) }
                                OutlinedButton(onClick = { digging = true }) {
                                    Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text(stringResource(Res.string.crate_dig))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
        if (content.songs.isEmpty() && content.shelves.isEmpty()) {
            item { Text(stringResource(Res.string.desktop_nothing_here_yet), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        itemsIndexed(content.songs, key = { i, s -> "${s.videoId}#$i" }) { index, song ->
            SongRow(song, index + 1, playing = currentSong?.videoId == song.videoId && isPlaying, actions) {
                actions.play(content.songs, index)
            }
        }
        items(content.shelves, key = { "shelf:" + it.title }) { shelf ->
            Spacer(Modifier.height(28.dp))
            Text(shelf.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(shelf.items) { item ->
                    Column(
                        Modifier.width(160.dp).clip(RoundedCornerShape(10.dp))
                            .clickable { openShelfItem(item, listOf(shelf), shelf.title, actions) },
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(160.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C1C1E)),
                        )
                        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                        Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** One song in a list: click plays, right-click offers Play next, Add to queue, Download and Share. */
@Composable
internal fun SongRow(song: Song, number: Int?, playing: Boolean, actions: AppActions, onClick: () -> Unit) {
    val downloads = DesktopDownloads.shared
    // The menu is built outside composition, so its words are read here.
    val playNext = stringResource(Res.string.play_next)
    val addToQueue = stringResource(Res.string.add_to_queue)
    val removeDownload = stringResource(Res.string.desktop_remove_download)
    val download = stringResource(Res.string.queue_download)
    val share = stringResource(Res.string.share)
    ContextMenuArea(items = {
        listOf(
            ContextMenuItem(playNext) { actions.playNext(song) },
            ContextMenuItem(addToQueue) { actions.addToQueue(song) },
            if (song.videoId in downloads.saved.value) {
                ContextMenuItem(removeDownload) { downloads.remove(song.videoId) }
            } else {
                ContextMenuItem(download) { downloads.download(listOf(song)) }
            },
            ContextMenuItem(share) { DesktopShare.open(ShareItem.song(song)) },
        )
    }) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                if (playing) Icon(Icons.Rounded.GraphicEq, contentDescription = stringResource(Res.string.desktop_playing), tint = Color.White, modifier = Modifier.size(18.dp))
                else if (number != null) Text("$number", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AsyncImage(
                model = song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1C1C1E)),
            )
            Column(Modifier.weight(1f)) {
                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal)
                Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SongDownloadMark(song.videoId)
            song.durationText?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
