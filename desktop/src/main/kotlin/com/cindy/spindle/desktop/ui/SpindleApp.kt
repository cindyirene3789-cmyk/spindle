package com.cindy.spindle.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cindy.spindle.desktop.DesktopPlayerHost
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_added_to_queue
import com.music.bitchord.sharedui.resources.desktop_back
import com.music.bitchord.sharedui.resources.desktop_equalizer
import com.music.bitchord.sharedui.resources.desktop_home
import com.music.bitchord.sharedui.resources.desktop_playing_next
import com.music.bitchord.sharedui.resources.desktop_settings
import com.music.bitchord.sharedui.resources.explore
import com.music.bitchord.sharedui.resources.library
import com.music.bitchord.sharedui.resources.search
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Where the main area is. Tabs are the roots; pages stack on top of them. */
/** Pages asked for from outside the window's content, such as the menu bar. */
object DesktopNav {
    val requests = kotlinx.coroutines.flow.MutableSharedFlow<Page>(extraBufferCapacity = 1)
}

sealed interface Page {
    data object Home : Page
    data object Search : Page
    data object Explore : Page
    data object Library : Page
    data object Settings : Page
    data object Equalizer : Page
    data class Browse(val browseId: String, val title: String, val thumbnailUrl: String?, val type: BrowseType) : Page
    data class Mood(val title: String, val browseId: String, val params: String?) : Page
    /** Find Your Mood's Show all: every mood and activity as a tile. */
    data object Moods : Page
    /** A downloaded album or playlist; null lists every downloaded song. */
    data class Downloaded(val collectionId: String?) : Page
}

/** What every page can ask of the app. */
class AppActions(
    val play: (List<Song>, Int) -> Unit,
    val open: (Page) -> Unit,
    val playNext: (Song) -> Unit,
    val addToQueue: (Song) -> Unit,
    /** A short note at the bottom of the window. */
    val showMessage: (String) -> Unit = {},
)

@Composable
fun SpindleApp(settings: DesktopSettings, player: PlayerController, host: DesktopPlayerHost, startPage: Page = Page.Home) {
    VisibleWindowLifecycle { SpindleAppContent(settings, player, host, startPage) }
}

@Composable
private fun SpindleAppContent(settings: DesktopSettings, player: PlayerController, host: DesktopPlayerHost, startPage: Page) {
    val stack = remember { mutableStateListOf(startPage) }
    val scope = rememberCoroutineScope()

    // The equaliser follows the saved settings, including changes made while a song plays.
    LaunchedEffect(settings) { settings.equalizer.collect { player.setEqualizer(it.tuning()) } }
    LaunchedEffect(settings) { settings.playbackSpeed.collect(player::setSpeed) }
    LaunchedEffect(settings) { settings.vinylCrackle.collect(player::setCrackle) }
    var nowPlayingOpen by remember { mutableStateOf(false) }
    val state by player.state.collectAsState()
    val message by host.message.collectAsState()
    val sharing by com.cindy.spindle.desktop.share.DesktopShare.request.collectAsState()
    sharing?.let { item -> com.cindy.spindle.desktop.share.ShareWindow(item) { com.cindy.spindle.desktop.share.DesktopShare.request.value = null } }

    // Loop and Shuffle are saved as they change, so they come back next launch.
    LaunchedEffect(player) {
        player.state.map { it.queue.repeatMode to it.queue.shuffle }.distinctUntilChanged().collect { (repeat, shuffle) ->
            if (settings.repeatMode.value != repeat) settings.setRepeatMode(repeat)
            if (settings.shuffle.value != shuffle) settings.setShuffle(shuffle)
        }
    }
    // The playhead is copied on this thread, the one that draws it.
    LaunchedEffect(player) {
        while (true) { player.reportPosition(); delay(100) }
    }
    LaunchedEffect(player) {
        player.state.map { it.song }.distinctUntilChanged().collect { song -> song?.let(settings::addRecentlyPlayed) }
    }
    LaunchedEffect(message) {
        if (message != null) { delay(4_000); host.clearMessage() }
    }
    LaunchedEffect(state.error) { state.error?.let { host.showMessage(getString(it.message)) } }

    val actions = remember(player) {
        AppActions(
            play = { songs, index -> player.playSongs(songs, index) },
            open = { page -> stack.add(page) },
            playNext = { song ->
                player.playNext(song)
                scope.launch { host.showMessage(getString(Res.string.desktop_playing_next, song.title)) }
            },
            addToQueue = { song ->
                player.addToQueue(song)
                scope.launch { host.showMessage(getString(Res.string.desktop_added_to_queue, song.title)) }
            },
            showMessage = host::showMessage,
        )
    }
    fun selectTab(tab: Page) { stack.clear(); stack.add(tab) }
    // The menu bar's "Equalizer…" opens it like the sidebar does.
    LaunchedEffect(Unit) { DesktopNav.requests.collect { nowPlayingOpen = false; selectTab(it) } }

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
                e.key == Key.Escape && nowPlayingOpen -> { nowPlayingOpen = false; true }
                e.key == Key.Escape && stack.size > 1 -> { stack.removeAt(stack.lastIndex); true }
                else -> false
            }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Sidebar(current = stack.first(), onSelect = ::selectTab)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    PageContent(stack.last(), settings, player, actions)
                    if (stack.size > 1) {
                        IconButton(
                            onClick = { stack.removeAt(stack.lastIndex) },
                            modifier = Modifier.padding(12.dp).size(40.dp).clip(RoundedCornerShape(20.dp))
                                .background(Color.Black.copy(alpha = 0.55f)),
                        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.desktop_back), tint = Color.White) }
                    }
                }
            }
            if (state.song != null) {
                MiniPlayer(state = state, player = player, onOpen = { nowPlayingOpen = true })
            }
        }
        AnimatedVisibility(
            visible = nowPlayingOpen && state.song != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            NowPlayingPage(settings, player, actions, onClose = { nowPlayingOpen = false }, onOpenPage = { page ->
                nowPlayingOpen = false
                stack.add(page)
            })
        }
        message?.let {
            Snackbar(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp, start = 24.dp, end = 24.dp)) { Text(it) }
        }
    }
}

@Composable
private fun PageContent(page: Page, settings: DesktopSettings, player: PlayerController, actions: AppActions) {
    val state by player.state.collectAsState()
    when (page) {
        Page.Home -> HomePage(actions, state.song, state.isPlaying)
        Page.Search -> SearchPage(settings, actions, state.song, state.isPlaying)
        Page.Explore -> ExplorePage(actions)
        Page.Library -> LibraryPage(settings, actions, state.song, state.isPlaying)
        Page.Settings -> SettingsPage(settings)
        Page.Equalizer -> EqualizerPage(settings)
        is Page.Browse -> BrowsePage(page, actions, state.song, state.isPlaying)
        is Page.Mood -> MoodPage(page, actions, state.song, state.isPlaying)
        Page.Moods -> MoodsPage(actions)
        is Page.Downloaded -> DownloadedPage(page, actions, state.song, state.isPlaying)
    }
}

@Composable
private fun Sidebar(current: Page, onSelect: (Page) -> Unit) {
    Column(
        Modifier.width(220.dp).fillMaxHeight().background(Color(0xFF0D0D0F)).padding(horizontal = 12.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "Spindle",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 12.dp, bottom = 20.dp),
        )
        SidebarItem(stringResource(Res.string.desktop_home), Icons.Rounded.Home, current == Page.Home) { onSelect(Page.Home) }
        SidebarItem(stringResource(Res.string.search), Icons.Rounded.Search, current == Page.Search) { onSelect(Page.Search) }
        SidebarItem(stringResource(Res.string.explore), Icons.Rounded.Explore, current == Page.Explore) { onSelect(Page.Explore) }
        SidebarItem(stringResource(Res.string.library), Icons.Rounded.LibraryMusic, current == Page.Library) { onSelect(Page.Library) }
        SidebarItem(stringResource(Res.string.desktop_equalizer), Icons.Rounded.GraphicEq, current == Page.Equalizer) { onSelect(Page.Equalizer) }
        Spacer(Modifier.weight(1f))
        SidebarItem(stringResource(Res.string.desktop_settings), Icons.Rounded.Settings, current == Page.Settings) { onSelect(Page.Settings) }
    }
}

@Composable
private fun SidebarItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color.White else Color(0xFF8E8E93), modifier = Modifier.size(20.dp))
        Text(label, color = if (selected) Color.White else Color(0xFFD1D1D6), style = MaterialTheme.typography.bodyLarge)
    }
}
