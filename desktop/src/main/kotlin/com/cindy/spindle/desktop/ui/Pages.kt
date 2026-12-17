package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.withoutVideos
import com.music.bitchord.ui.screens.ExploreScreen
import com.music.bitchord.ui.screens.HomeScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Page data outlives the page: switching tabs and back does not reload it. */
internal val pageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal fun friendlyLoadError(t: Throwable): String =
    if (t is java.net.UnknownHostException || t.cause is java.net.UnknownHostException) {
        "You seem to be offline. Check your internet connection and try again."
    } else {
        "We couldn't load this right now. Please try again."
    }

internal fun ShelfItem.toSongOrNull(): Song? {
    val id = videoId ?: return null
    return Song(
        videoId = id,
        title = title,
        artist = InnertubeParser.artistFromSubtitle(subtitle),
        thumbnailUrl = thumbnailUrl,
        albumName = albumTitle,
        isVideo = isVideo,
    )
}

/** YouTube Music's id prefixes say what a browse id opens. */
internal fun browseTypeOf(browseId: String): BrowseType = when {
    browseId.startsWith("MPRE") || browseId.startsWith("OLAK") || browseId.startsWith("VLOLAK") -> BrowseType.ALBUM
    browseId.startsWith("UC") || browseId.startsWith("MPLA") -> BrowseType.ARTIST
    browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") -> BrowseType.PLAYLIST
    else -> BrowseType.OTHER
}

/** A card was clicked: songs play with their shelf as the queue, the rest open a page. */
internal fun openShelfItem(item: ShelfItem, shelves: List<HomeShelf>, shelfTitle: String, actions: AppActions) {
    if (item.videoId != null) {
        val shelf = shelves.firstOrNull { it.title == shelfTitle && item in it.items }
            ?: shelves.firstOrNull { item in it.items }
        val songs = shelf?.items?.mapNotNull { it.toSongOrNull() }.orEmpty().ifEmpty { listOfNotNull(item.toSongOrNull()) }
        actions.play(songs, songs.indexOfFirst { it.videoId == item.videoId }.coerceAtLeast(0))
        return
    }
    val id = item.browseId ?: return
    actions.open(Page.Browse(id, item.title, item.thumbnailUrl, browseTypeOf(id)))
}

internal object HomeModel {
    val state = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val refreshing = MutableStateFlow(false)
    val loadingMore = MutableStateFlow(false)
    private var continuation: String? = null
    private var started = false

    fun start() { if (!started) { started = true; load() } }

    fun load(refresh: Boolean = false) = pageScope.launch {
        if (refresh) refreshing.value = true else state.value = UiState.Loading
        YtMusicRepository.home()
            .onSuccess { feed ->
                continuation = feed.continuation
                state.value = UiState.Success(feed.shelves.withoutVideos())
            }
            .onFailure { if (!refresh || state.value !is UiState.Success) state.value = UiState.Error(friendlyLoadError(it)) }
        refreshing.value = false
    }

    fun loadMore() {
        val token = continuation ?: return
        if (loadingMore.value) return
        loadingMore.value = true
        pageScope.launch {
            YtMusicRepository.moreHome(token).onSuccess { feed ->
                continuation = feed.continuation
                val current = (state.value as? UiState.Success)?.data.orEmpty()
                state.value = UiState.Success(current + feed.shelves.withoutVideos())
            }
            loadingMore.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePage(actions: AppActions, currentSong: Song?, isPlaying: Boolean) {
    LaunchedEffect(Unit) { HomeModel.start() }
    val state by HomeModel.state.collectAsState()
    val refreshing by HomeModel.refreshing.collectAsState()
    val loadingMore by HomeModel.loadingMore.collectAsState()
    HomeScreen(
        state = state,
        listState = rememberLazyListState(),
        onItemClick = { item, shelf -> openShelfItem(item, (state as? UiState.Success)?.data.orEmpty(), shelf, actions) },
        onRetry = { HomeModel.load() },
        refreshing = refreshing,
        onRefresh = { HomeModel.load(refresh = true) },
        pullState = rememberPullToRefreshState(),
        contentPadding = PaddingValues(bottom = 24.dp),
        title = "Home",
        signedIn = false,
        onLoadMore = HomeModel::loadMore,
        loadingMore = loadingMore,
        currentSong = currentSong,
        isPlaying = isPlaying,
    )
}

private object ExploreModel {
    val state = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val releases = MutableStateFlow<List<ShelfItem>>(emptyList())
    val refreshing = MutableStateFlow(false)
    private var started = false

    fun start() { if (!started) { started = true; load() } }

    fun load(refresh: Boolean = false) = pageScope.launch {
        if (refresh) refreshing.value = true else state.value = UiState.Loading
        YtMusicRepository.moodAndGenres()
            .onSuccess { state.value = UiState.Success(it) }
            .onFailure { if (state.value !is UiState.Success) state.value = UiState.Error(friendlyLoadError(it)) }
        YtMusicRepository.newReleases().onSuccess { releases.value = it }
        refreshing.value = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorePage(actions: AppActions) {
    LaunchedEffect(Unit) { ExploreModel.start() }
    val state by ExploreModel.state.collectAsState()
    val releases by ExploreModel.releases.collectAsState()
    val refreshing by ExploreModel.refreshing.collectAsState()
    ExploreScreen(
        state = state,
        listState = rememberLazyListState(),
        onCategoryClick = { actions.open(Page.Mood(it.title, it.browseId, it.params)) },
        onRetry = { ExploreModel.load() },
        refreshing = refreshing,
        onRefresh = { ExploreModel.load(refresh = true) },
        pullState = rememberPullToRefreshState(),
        contentPadding = PaddingValues(bottom = 24.dp),
        newReleases = releases,
        onReleaseClick = { item -> openShelfItem(item, emptyList(), "", actions) },
    )
}

private val moodStates = HashMap<String, MutableStateFlow<UiState<List<HomeShelf>>>>()

private fun moodState(page: Page.Mood): MutableStateFlow<UiState<List<HomeShelf>>> = synchronized(moodStates) {
    moodStates.getOrPut(page.browseId + "|" + page.params) {
        MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading).also { flow -> loadMood(page, flow) }
    }
}

private fun loadMood(page: Page.Mood, flow: MutableStateFlow<UiState<List<HomeShelf>>>) = pageScope.launch {
    flow.value = UiState.Loading
    YtMusicRepository.moodGenreShelves(page.browseId, page.params)
        .onSuccess { flow.value = UiState.Success(it.withoutVideos()) }
        .onFailure { flow.value = UiState.Error(friendlyLoadError(it)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodPage(page: Page.Mood, actions: AppActions, currentSong: Song?, isPlaying: Boolean) {
    val flow = moodState(page)
    val state by flow.collectAsState()
    HomeScreen(
        state = state,
        listState = rememberLazyListState(),
        onItemClick = { item, shelf -> openShelfItem(item, (state as? UiState.Success)?.data.orEmpty(), shelf, actions) },
        onRetry = { loadMood(page, flow) },
        refreshing = false,
        onRefresh = { loadMood(page, flow) },
        pullState = rememberPullToRefreshState(),
        contentPadding = PaddingValues(top = 56.dp, bottom = 24.dp),
        title = page.title,
        signedIn = false,
        currentSong = currentSong,
        isPlaying = isPlaying,
    )
}
