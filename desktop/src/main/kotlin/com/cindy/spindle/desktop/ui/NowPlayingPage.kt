package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.ui.player.NowPlayingLayoutPicker
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.player.PlayerPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_close_player
import com.music.bitchord.sharedui.resources.desktop_go_to_album
import com.music.bitchord.sharedui.resources.desktop_go_to_artist
import com.music.bitchord.sharedui.resources.desktop_like_sign_in
import com.music.bitchord.sharedui.resources.desktop_lyrics_timing
import com.music.bitchord.sharedui.resources.desktop_start_radio
import com.music.bitchord.sharedui.resources.now_playing_layout
import com.music.bitchord.sharedui.resources.share
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The shared Now Playing screen over the whole window, with the Mac's controls wired in. */
@Composable
fun NowPlayingPage(
    settings: DesktopSettings,
    player: PlayerController,
    actions: AppActions,
    onClose: () -> Unit,
    onOpenPage: (Page) -> Unit,
) {
    val state by player.state.collectAsState()
    val song = state.song ?: return
    val layout by settings.layout.collectAsState()
    var lyrics by remember(song.videoId) { mutableStateOf<List<LyricLine>?>(null) }
    var lyricsSource by remember(song.videoId) { mutableStateOf<LyricsSource?>(null) }
    var lyricsUnavailable by remember(song.videoId) { mutableStateOf(false) }
    var lyricsOffsetOpen by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Lyrics are looked up once the length is known, which the matchers use to pick the right recording.
    LaunchedEffect(song.videoId, state.durationMs > 0) {
        if (state.durationMs <= 0) return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            runCatching { LyricsRepository.lyrics(song.videoId, song.title, song.artist, state.durationMs, song.albumName) }.getOrNull()
        }
        lyrics = result?.lines
        lyricsSource = result?.source
        lyricsUnavailable = result == null
    }

    fun openArtist(browseId: String?, name: String) {
        if (browseId != null) {
            onOpenPage(Page.Browse(browseId, name, null, BrowseType.ARTIST))
            return
        }
        pageScope.launch {
            val id = YtMusicRepository.findArtistPageId(name).getOrNull() ?: return@launch
            withContext(Dispatchers.Main) { onOpenPage(Page.Browse(id, name, null, BrowseType.ARTIST)) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val queue = state.queue
        NowPlayingScreen(
            song = song,
            isPlaying = state.isPlaying,
            isLoading = state.isLoading,
            position = player.position,
            durationMs = state.durationMs,
            audioVersionSwitching = false,
            qualityUpgraded = false,
            queue = queue.playOrder,
            queueIndex = queue.position,
            hasPrevious = true,
            hasNext = queue.hasNext,
            repeatMode = queue.repeatMode,
            shuffleEnabled = queue.shuffle,
            autoplayEnabled = false,
            signedIn = false,
            accountName = null,
            likeStatus = LikeStatus.INDIFFERENT,
            onToggleLike = { scope.launch { PlayerPlatform.host.showMessage(getString(Res.string.desktop_like_sign_in, com.cindy.spindle.desktop.Platform.systemName)) } },
            onPlayPause = player::togglePlayPause,
            onNext = player::next,
            onPrevious = player::previous,
            onBlockedControl = {},
            onSeek = player::seekTo,
            onSeekFraction = player::seekFraction,
            onToggleShuffle = player::toggleShuffle,
            onCycleRepeat = player::cycleRepeat,
            onToggleAutoplay = {},
            onJumpTo = player::jumpTo,
            onRemoveFromQueue = player::removeFromQueue,
            onMoveInQueue = player::moveInQueue,
            onClearQueue = { player.clearQueue(); onClose() },
            onOpenMenu = { menuOpen = true },
            onOpenAlbum = { albumId -> onOpenPage(Page.Browse(albumId, song.albumName ?: song.title, song.thumbnailUrl, BrowseType.ALBUM)) },
            onOpenArtist = ::openArtist,
            onOpenPlaybackSource = {},
            onListenTogether = {},
            lyrics = lyrics,
            lyricsSource = lyricsSource,
            lyricsProviderStates = emptyMap(),
            onSelectLyricsProvider = {},
            lyricsUnavailable = lyricsUnavailable,
            lyricsOffsetOpen = lyricsOffsetOpen,
            onDismissLyricsOffset = { lyricsOffsetOpen = false },
            windowWidth = maxWidth,
            windowHeight = maxHeight,
            menuOpen = { menuOpen },
            layout = layout,
            onOpenLayoutPicker = { pickerOpen = true },
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp).size(40.dp)
                .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.5f)),
        ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(Res.string.desktop_close_player), tint = Color.White) }

        Box(Modifier.align(Alignment.TopEnd).padding(top = 56.dp, end = 24.dp)) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text(stringResource(Res.string.now_playing_layout)) }, onClick = { menuOpen = false; pickerOpen = true })
                DropdownMenuItem(text = { Text(stringResource(Res.string.desktop_lyrics_timing)) }, onClick = { menuOpen = false; lyricsOffsetOpen = true })
                DropdownMenuItem(text = { Text(stringResource(Res.string.share)) }, onClick = {
                    menuOpen = false
                    com.cindy.spindle.desktop.share.DesktopShare.open(com.cindy.spindle.desktop.share.ShareItem.song(song))
                })
                song.albumId?.let { albumId ->
                    DropdownMenuItem(text = { Text(stringResource(Res.string.desktop_go_to_album)) }, onClick = {
                        menuOpen = false
                        onOpenPage(Page.Browse(albumId, song.albumName ?: song.title, song.thumbnailUrl, BrowseType.ALBUM))
                    })
                }
                DropdownMenuItem(text = { Text(stringResource(Res.string.desktop_go_to_artist)) }, onClick = { menuOpen = false; openArtist(song.artistId, song.artist) })
                DropdownMenuItem(text = { Text(stringResource(Res.string.desktop_start_radio)) }, onClick = {
                    menuOpen = false
                    pageScope.launch {
                        val radio = YtMusicRepository.radio(song.videoId).getOrNull().orEmpty().filterNot { it.videoId == song.videoId }
                        withContext(Dispatchers.Main) { actions.play(listOf(song) + radio, 0) }
                    }
                })
            }
        }
    }

    if (pickerOpen) {
        Dialog(onDismissRequest = { pickerOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.widthIn(max = 520.dp).padding(16.dp), shape = MaterialTheme.shapes.extraLarge) {
                NowPlayingLayoutPicker(
                    selected = layout,
                    onApply = { settings.setLayout(it); pickerOpen = false },
                    onDismiss = { pickerOpen = false },
                    artwork = song.thumbnailUrl,
                    availableHeight = 760.dp,
                    onChooseMedium = { settings.setVinylAppearance(settings.vinylAppearance.value.copy(medium = it)) },
                )
            }
        }
    }
}
