package com.music.bitchord.data.playlist

import com.music.bitchord.data.model.Song

/**
 * A playlist cut in two like a record: Side A from the top, Side B the rest.
 * The cut falls where the running time first reaches half, so each side is
 * about as long as the other. Where some songs have no length, each counts as
 * the average of those that do; with none known, it splits by count.
 */
object VinylSides {
    /** Fewer songs than this and a side would be one or two tracks: no sides. */
    const val MIN_SONGS = 4

    fun hasSides(songs: List<Song>): Boolean = songs.size >= MIN_SONGS

    /** Index of the first Side B song. */
    fun splitIndex(songs: List<Song>): Int {
        if (songs.size < 2) return songs.size
        val known = songs.map { seconds(it.durationText) }
        val average = known.filterNotNull().takeIf { it.isNotEmpty() }?.average()
            ?: return (songs.size + 1) / 2
        val lengths = known.map { it?.toDouble() ?: average }
        val half = lengths.sum() / 2
        var run = 0.0
        for (i in lengths.indices) {
            val before = run
            run += lengths[i]
            if (run >= half) {
                // The song that crosses the middle goes to whichever side it
                // leaves closer to even, and each side keeps at least one song.
                val endHere = if (run - half <= half - before) i + 1 else i
                return endHere.coerceIn(1, songs.size - 1)
            }
        }
        return songs.size - 1
    }

    fun sideA(songs: List<Song>): List<Song> = songs.subList(0, splitIndex(songs))

    fun sideB(songs: List<Song>): List<Song> = songs.subList(splitIndex(songs), songs.size)

    /** "3:45" or "1:02:03" in seconds; null when it isn't a length. */
    fun seconds(text: String?): Int? {
        val parts = text?.trim()?.split(':')?.takeIf { it.size in 2..3 } ?: return null
        val numbers = parts.map { it.toIntOrNull() ?: return null }
        return numbers.fold(0) { total, n -> total * 60 + n }.takeIf { it > 0 }
    }
}
