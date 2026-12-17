package com.cindy.spindle.desktop.playback

import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.RepeatModes
import kotlin.random.Random

/**
 * The queue as an immutable value: the songs in the order they were queued, the
 * order they play in (shuffled or not), and where playback is. Every move returns
 * a new queue, so the controller can publish it as state without copying.
 */
data class PlaybackQueue(
    val songs: List<Song> = emptyList(),
    /** Indices into [songs] in play order. The identity order while shuffle is off. */
    val order: List<Int> = songs.indices.toList(),
    /** Position in [order]; -1 when empty. */
    val position: Int = if (songs.isEmpty()) -1 else 0,
    val repeatMode: Int = RepeatModes.OFF,
    val shuffle: Boolean = false,
) {
    val current: Song? get() = order.getOrNull(position)?.let(songs::getOrNull)

    /** The queue as it plays, for the Up next list. */
    val playOrder: List<Song> get() = order.map(songs::get)

    val hasNext: Boolean get() = songs.isNotEmpty() && (position < order.lastIndex || repeatMode == RepeatModes.ALL)
    val hasPrevious: Boolean get() = songs.isNotEmpty() && (position > 0 || repeatMode == RepeatModes.ALL)

    /** The Next button and a swipe: Loop one does not trap a manual skip. */
    fun skipNext(): PlaybackQueue = when {
        songs.isEmpty() -> this
        position < order.lastIndex -> copy(position = position + 1)
        repeatMode == RepeatModes.ALL -> copy(position = 0)
        else -> this
    }

    fun skipPrevious(): PlaybackQueue = when {
        songs.isEmpty() -> this
        position > 0 -> copy(position = position - 1)
        repeatMode == RepeatModes.ALL -> copy(position = order.lastIndex)
        else -> this
    }

    /** What plays when a song ends by itself; null means stop at the end. */
    fun afterCompletion(): PlaybackQueue? = when {
        songs.isEmpty() -> null
        repeatMode == RepeatModes.ONE -> this
        position < order.lastIndex -> copy(position = position + 1)
        repeatMode == RepeatModes.ALL -> copy(position = 0)
        else -> null
    }

    /** Off, then all, then one, then off: the order the phone's Loop button cycles. */
    fun cycleRepeat(): PlaybackQueue = copy(
        repeatMode = when (repeatMode) {
            RepeatModes.OFF -> RepeatModes.ALL
            RepeatModes.ALL -> RepeatModes.ONE
            else -> RepeatModes.OFF
        },
    )

    /**
     * Shuffle keeps the current song playing and puts it first; the rest follow in a
     * random order. Turning it off returns to the queued order at the same song.
     */
    fun toggleShuffle(random: Random = Random.Default): PlaybackQueue {
        if (songs.isEmpty()) return copy(shuffle = !shuffle)
        val currentIndex = order[position]
        return if (shuffle) {
            copy(shuffle = false, order = songs.indices.toList(), position = currentIndex)
        } else {
            val rest = songs.indices.filter { it != currentIndex }.shuffled(random)
            copy(shuffle = true, order = listOf(currentIndex) + rest, position = 0)
        }
    }

    /** Jump to a row of the Up next list (a position in play order). */
    fun jumpTo(playPosition: Int): PlaybackQueue =
        if (playPosition in order.indices) copy(position = playPosition) else this

    /** Plays [song] after the current one. */
    fun playNext(song: Song): PlaybackQueue {
        if (songs.isEmpty()) return withSongs(listOf(song), 0)
        val newIndex = songs.size
        val newOrder = order.toMutableList().apply { add(position + 1, newIndex) }
        return copy(songs = songs + song, order = newOrder)
    }

    fun addToEnd(song: Song): PlaybackQueue {
        if (songs.isEmpty()) return withSongs(listOf(song), 0)
        return copy(songs = songs + song, order = order + songs.size)
    }

    /** Removes a row of the Up next list; removing the current song is refused. */
    fun removeAt(playPosition: Int): PlaybackQueue {
        if (playPosition !in order.indices || playPosition == position) return this
        val removedIndex = order[playPosition]
        val newSongs = songs.filterIndexed { i, _ -> i != removedIndex }
        val newOrder = order.filterIndexed { i, _ -> i != playPosition }.map { if (it > removedIndex) it - 1 else it }
        return copy(songs = newSongs, order = newOrder, position = if (playPosition < position) position - 1 else position)
    }

    /** Moves a row of the Up next list, keeping the current song current. */
    fun move(from: Int, to: Int): PlaybackQueue {
        if (from !in order.indices || to !in order.indices || from == to) return this
        val currentIndex = order[position]
        val newOrder = order.toMutableList().apply { add(to, removeAt(from)) }
        return copy(order = newOrder, position = newOrder.indexOf(currentIndex))
    }

    /** A new list of songs starting at [startIndex], keeping Loop and Shuffle as they are. */
    fun withSongs(newSongs: List<Song>, startIndex: Int, random: Random = Random.Default): PlaybackQueue {
        if (newSongs.isEmpty()) return PlaybackQueue(repeatMode = repeatMode, shuffle = shuffle)
        val start = startIndex.coerceIn(newSongs.indices)
        val fresh = PlaybackQueue(songs = newSongs, position = start, repeatMode = repeatMode)
        return if (shuffle) fresh.toggleShuffle(random) else fresh
    }
}
