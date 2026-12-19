package com.cindy.spindle.desktop.download

import com.cindy.spindle.desktop.Platform
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.StreamFetch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A song saved on this computer: its details and the file it lives in, inside the downloads folder. */
@Serializable
data class SavedSong(
    val song: Song,
    val file: String,
    val bytes: Long,
    /** Downloaded on its own (song menu), so removing an album or playlist keeps it. */
    val single: Boolean = false,
)

/** An album or playlist the listener downloaded, with its songs in order. */
@Serializable
data class SavedCollection(
    val id: String,
    val title: String,
    val thumbnailUrl: String?,
    val album: Boolean,
    val videoIds: List<String>,
)

@Serializable
private data class DownloadIndex(
    val songs: List<SavedSong> = emptyList(),
    val collections: List<SavedCollection> = emptyList(),
)

/** Where a song is on its way to disk. A saved song has no entry here. */
sealed interface DownloadProgress {
    data object Queued : DownloadProgress
    data class Running(val fraction: Float) : DownloadProgress
    data object Failed : DownloadProgress
}

/**
 * The computer app's downloads: the one owner of the saved files and of the
 * list that says what they are.
 *
 * Songs are fetched one at a time, by the same shared [StreamFetch] the phone
 * uses, into a `.part` file that is renamed only once it is whole, so a song
 * is either saved and playable or not saved at all. The list is written beside
 * and moved over, like the settings file, so a crash never leaves half of it.
 *
 * @param fetchSong writes [Song]'s audio to the stream and returns the file
 *   extension it is in. Replaced in tests.
 */
class DesktopDownloads(
    private val dir: File,
    private val fetchSong: suspend (Song, OutputStream, (Float) -> Unit) -> String = ::fetchFromYouTube,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val indexFile = File(dir, "downloads.json")

    private val _saved = MutableStateFlow<Map<String, SavedSong>>(emptyMap())
    /** Saved songs by video id, only ones whose file is on disk. */
    val saved: StateFlow<Map<String, SavedSong>> = _saved.asStateFlow()

    private val _collections = MutableStateFlow<List<SavedCollection>>(emptyList())
    /** Downloaded albums and playlists, newest first. */
    val collections: StateFlow<List<SavedCollection>> = _collections.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val progress: StateFlow<Map<String, DownloadProgress>> = _progress.asStateFlow()

    private val queue = Channel<Song>(Channel.UNLIMITED)

    init {
        load()
        scope.launch { for (song in queue) fetchOne(song) }
    }

    /**
     * Saves [songs], skipping ones already saved or on their way. With a [collection]
     * the album or playlist is remembered too, so Library can list it.
     */
    fun download(songs: List<Song>, collection: SavedCollection? = null) {
        if (collection != null) {
            _collections.update { list -> listOf(collection) + list.filterNot { it.id == collection.id } }
        } else {
            // Already saved as part of an album: it now also stays when that album is removed.
            _saved.update { map -> map + songs.mapNotNull { s -> map[s.videoId]?.let { s.videoId to it.copy(single = true) } } }
        }
        save()
        for (song in songs.distinctBy { it.videoId }) {
            if (song.videoId in _saved.value) continue
            // Marked before queueing, so a song already on its way with an album still ends up kept on its own.
            if (collection == null) singles.add(song.videoId)
            if (claim(song.videoId)) queue.trySend(song)
        }
    }

    /** Songs asked for on their own, remembered until they are saved. */
    private val singles = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Marks a song queued unless it is already queued or running; true when this call queued it. */
    private fun claim(videoId: String): Boolean {
        var claimed = false
        _progress.update { map ->
            when (map[videoId]) {
                DownloadProgress.Queued, is DownloadProgress.Running -> map
                else -> { claimed = true; map + (videoId to DownloadProgress.Queued) }
            }
        }
        return claimed
    }

    /** Deletes one saved song. Albums and playlists that hold it simply show it as not downloaded. */
    fun remove(videoId: String) {
        val entry = _saved.value[videoId] ?: return
        _saved.update { it - videoId }
        save()
        deleteFile(File(dir, entry.file))
    }

    /**
     * Forgets an album or playlist and deletes its songs, except ones another download still
     * needs. Also cancels it: its songs still waiting are skipped, and one being fetched is
     * deleted when it lands.
     */
    fun removeCollection(id: String) {
        val removed = _collections.value.firstOrNull { it.id == id } ?: return
        _collections.update { list -> list.filterNot { it.id == id } }
        val gone = mutableListOf<File>()
        for (videoId in removed.videoIds.distinct()) {
            if (wanted(videoId)) continue
            _progress.update { if (it[videoId] == DownloadProgress.Queued || it[videoId] == DownloadProgress.Failed) it - videoId else it }
            val entry = _saved.value[videoId] ?: continue
            _saved.update { it - videoId }
            gone += File(dir, entry.file)
        }
        save()
        gone.forEach(::deleteFile)
    }

    /** Whether any download still asks for this song: an album or playlist, or a song menu. */
    private fun wanted(videoId: String): Boolean =
        videoId in singles || _saved.value[videoId]?.single == true || _collections.value.any { videoId in it.videoIds }

    /**
     * Deletes a saved file. Windows won't delete a file that is playing; it then goes when the
     * app quits, and anything still left is cleared at the next start (see [load]).
     */
    private fun deleteFile(file: File) {
        if (!file.delete() && file.exists()) file.deleteOnExit()
    }

    /** The saved file for a song, or null when it isn't saved or the file has gone. */
    fun fileFor(videoId: String): File? =
        _saved.value[videoId]?.let { File(dir, it.file) }?.takeIf { it.isFile }

    private suspend fun fetchOne(song: Song) {
        val id = song.videoId
        // Saved meanwhile, or its album was removed while it waited.
        if (id in _saved.value || !wanted(id)) { _progress.update { it - id }; return }
        _progress.update { it + (id to DownloadProgress.Running(0f)) }
        dir.mkdirs()
        val part = File(dir, "$id.part")
        try {
            var shown = -1
            val ext = part.outputStream().buffered().use { out ->
                fetchSong(song, out) { fraction ->
                    // Whole percents only: a progress update per 64 KB would redraw the page hundreds of times.
                    val percent = (fraction * 100).toInt()
                    if (percent != shown) {
                        shown = percent
                        _progress.update { it + (id to DownloadProgress.Running(fraction.coerceIn(0f, 1f))) }
                    }
                }
            }
            val target = File(dir, "$id.$ext")
            moveOver(part, target)
            if (!wanted(id)) {
                // Its album was removed while this song was on its way.
                deleteFile(target)
                _progress.update { it - id }
                return
            }
            _saved.update { it + (id to SavedSong(song, target.name, target.length(), single = singles.remove(id))) }
            // Written down before the song stops showing as in progress, so "done" always means on disk too.
            save()
            _progress.update { it - id }
        } catch (e: CancellationException) {
            part.delete()
            throw e
        } catch (t: Throwable) {
            part.delete()
            singles.remove(id)
            System.err.println("Spindle: download failed for $id: ${t::class.simpleName}: ${t.message}")
            _progress.update { it + (id to DownloadProgress.Failed) }
        }
    }

    private fun load() {
        val index = runCatching {
            if (indexFile.isFile) json.decodeFromString(DownloadIndex.serializer(), indexFile.readText()) else DownloadIndex()
        }.getOrElse {
            System.err.println("Spindle: couldn't read the downloads list: ${it.message}")
            DownloadIndex()
        }
        // A file deleted outside the app is not saved any more; it streams again instead.
        _saved.value = index.songs.filter { File(dir, it.file).isFile }.associateBy { it.song.videoId }
        _collections.value = index.collections
        // Left by a download the app was closed during, or by a removal Windows couldn't finish.
        val listed = _saved.value.values.map { it.file }.toSet()
        dir.listFiles { f -> f.name.endsWith(".part") || (f.extension in AUDIO_EXTENSIONS && f.name !in listed) }
            ?.forEach { it.delete() }
        if (_saved.value.size != index.songs.size) save()
    }

    @Synchronized
    private fun save() {
        runCatching {
            dir.mkdirs()
            val index = DownloadIndex(_saved.value.values.toList(), _collections.value)
            val temp = File(dir, indexFile.name + ".tmp")
            temp.writeText(json.encodeToString(DownloadIndex.serializer(), index))
            moveOver(temp, indexFile)
        }.onFailure { System.err.println("Spindle: couldn't save the downloads list: ${it.message}") }
    }

    companion object {
        private val AUDIO_EXTENSIONS = setOf("m4a", "webm")

        /**
         * Replaces [to] with [from] in one step where the disk allows it. A plain rename
         * won't replace an existing file on Windows, and deleting first would leave a moment
         * with neither file.
         */
        private fun moveOver(from: File, to: File) {
            try {
                Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }

        /** The best audio on offer, as the phone's default download quality. */
        private const val BEST_KBPS = Int.MAX_VALUE

        /** The app's downloads, in the app's data folder (Application Support on a Mac, AppData on Windows). */
        val shared: DesktopDownloads by lazy {
            // A screen tour points this at a scratch folder so it never touches the listener's downloads.
            val dir = System.getProperty("spindle.downloadsDir")?.takeIf { it.isNotBlank() }?.let(::File)
            DesktopDownloads(dir ?: Platform.downloadsDir())
        }

        suspend fun fetchFromYouTube(song: Song, sink: OutputStream, onProgress: (Float) -> Unit): String {
            val stream = StreamResolver.resolveForDownload(song.videoId, BEST_KBPS)
            StreamFetch.fetch(song.videoId, stream, BEST_KBPS, requireM4a = false, sink = sink) { written, total ->
                onProgress(written.toFloat() / total)
            }
            return stream.downloadExtension
        }
    }
}
