package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.screens.SearchScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Search keeps its query and results while you visit other tabs, like the phone. */
internal object SearchModel {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(SearchFilter.entries.first())
    val results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val suggestions = MutableStateFlow<List<String>>(emptyList())
    val typeahead = MutableStateFlow<List<SearchResult>>(emptyList())
    val loadingMore = MutableStateFlow(false)
    private var continuation: String? = null
    private var typing: Job? = null
    private var searching: Job? = null

    fun onQueryChange(value: String) {
        query.value = value
        typing?.cancel()
        if (value.isBlank()) {
            suggestions.value = emptyList(); typeahead.value = emptyList(); results.value = null
            return
        }
        // Wait for a pause in typing before asking, so every keystroke is not a request.
        typing = pageScope.launch {
            delay(250)
            YtMusicRepository.searchSuggestions(value).onSuccess { suggestions.value = it }
            YtMusicRepository.searchTypeahead(value).onSuccess { typeahead.value = it.rows }
        }
    }

    fun submit(value: String = query.value) {
        val q = value.trim()
        if (q.isEmpty()) return
        query.value = q
        typing?.cancel()
        suggestions.value = emptyList(); typeahead.value = emptyList()
        searching?.cancel()
        results.value = UiState.Loading
        searching = pageScope.launch {
            YtMusicRepository.searchPage(q, filter.value)
                .onSuccess { continuation = it.continuation; results.value = UiState.Success(it.rows) }
                .onFailure { results.value = UiState.Error(friendlyLoadError(it)) }
        }
    }

    fun setFilter(value: SearchFilter) {
        filter.value = value
        if (query.value.isNotBlank() && results.value != null) submit()
    }

    fun loadMore() {
        val token = continuation ?: return
        if (loadingMore.value) return
        loadingMore.value = true
        pageScope.launch {
            YtMusicRepository.searchContinuation(token, filter.value).onSuccess { page ->
                continuation = page.continuation
                val current = (results.value as? UiState.Success)?.data.orEmpty()
                results.value = UiState.Success(current + page.rows)
            }
            loadingMore.value = false
        }
    }
}

private fun Song.historyEntry() = SearchHistoryEntity(
    id = videoId, title = title, subtitle = "Song • $artist", artworkUrl = thumbnailUrl,
    entityType = EntityType.TRACK, isVideo = isVideo,
)

private fun BrowseItem.historyEntry() = SearchHistoryEntity(
    id = browseId, title = title, subtitle = subtitle, artworkUrl = thumbnailUrl,
    entityType = when (type) {
        BrowseType.ALBUM -> EntityType.ALBUM
        BrowseType.ARTIST -> EntityType.ARTIST
        BrowseType.PLAYLIST -> EntityType.PLAYLIST
        BrowseType.OTHER -> EntityType.OTHER
    },
)

@Composable
fun SearchPage(settings: DesktopSettings, actions: AppActions, currentSong: Song?, isPlaying: Boolean) {
    val query by SearchModel.query.collectAsState()
    val filter by SearchModel.filter.collectAsState()
    val results by SearchModel.results.collectAsState()
    val suggestions by SearchModel.suggestions.collectAsState()
    val typeahead by SearchModel.typeahead.collectAsState()
    val loadingMore by SearchModel.loadingMore.collectAsState()
    val history by settings.searchHistory.collectAsState()
    var focusRequested by remember { mutableStateOf(true) }
    var scrollReset by remember { mutableIntStateOf(0) }
    LaunchedEffect(results) { if (results is UiState.Loading) scrollReset++ }

    fun playSongs(songs: List<Song>, index: Int) {
        songs.getOrNull(index)?.let { settings.addSearch(it.historyEntry()) }
        actions.play(songs, index)
    }
    fun openBrowse(item: BrowseItem) {
        settings.addSearch(item.historyEntry())
        actions.open(Page.Browse(item.browseId, item.title, item.thumbnailUrl, item.type))
    }

    SearchScreen(
        query = query,
        onQueryChange = SearchModel::onQueryChange,
        filter = filter,
        currentSong = currentSong,
        isPlaying = isPlaying,
        onFilterChange = SearchModel::setFilter,
        results = results,
        loadingMore = loadingMore,
        onLoadMore = SearchModel::loadMore,
        listState = rememberLazyListState(),
        scrollResetTrigger = scrollReset,
        focusRequested = focusRequested,
        onFocusHandled = { focusRequested = false },
        onSongClick = ::playSongs,
        onSongLongPress = actions.playNext,
        onSongSwipe = actions.addToQueue,
        onTopResultPlay = { playSongs(listOf(it), 0) },
        onTopResultPlaylist = { song -> pageScope.launch {
            val radio = YtMusicRepository.radio(song.videoId).getOrNull().orEmpty()
            val songs = listOf(song) + radio.filterNot { it.videoId == song.videoId }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { playSongs(songs, 0) }
        } },
        onBrowseClick = ::openBrowse,
        history = history,
        suggestions = suggestions,
        typeaheadResults = typeahead,
        onSubmit = { SearchModel.submit() },
        onSuggestionClick = { SearchModel.submit(it) },
        onHistoryClick = { entry ->
            when (entry.entityType) {
                EntityType.TRACK -> playSongs(listOf(Song(entry.id, entry.title, entry.subtitle.substringAfter("• "), entry.artworkUrl, isVideo = entry.isVideo)), 0)
                else -> actions.open(Page.Browse(entry.id, entry.title, entry.artworkUrl, browseTypeOf(entry.id)))
            }
        },
        onHistoryRemove = settings::removeSearch,
        onHistoryClear = settings::clearSearches,
        contentPadding = PaddingValues(bottom = 24.dp),
        topPadding = 16.dp,
    )
}
