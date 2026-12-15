package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityShelfTest {

    @Test
    fun communityShelfIsFoundByTitleInAnyCaseOrSpacing() {
        assertTrue(HomeShelf(title = "Trending community playlists", items = emptyList()).isCommunityShelf())
        assertTrue(HomeShelf(title = "  TRENDING COMMUNITY PLAYLISTS ", items = emptyList()).isCommunityShelf())
        assertTrue(HomeShelf(title = "急上昇のコミュニティ再生リスト", items = emptyList()).isCommunityShelf())
    }

    @Test
    fun communityShelfIsFoundByStrapline() {
        assertTrue(HomeShelf(title = "Playlists", items = emptyList(), subtitle = "From the community").isCommunityShelf())
        assertTrue(HomeShelf(title = "Danh sách phát", items = emptyList(), subtitle = "Từ cộng đồng").isCommunityShelf())
    }

    @Test
    fun otherShelvesKeepTheirOrdinaryCards() {
        assertFalse(HomeShelf(title = "Quick picks", items = emptyList()).isCommunityShelf())
        assertFalse(HomeShelf(title = "Featured playlists for you", items = emptyList()).isCommunityShelf())
        assertFalse(HomeShelf(title = "Community", items = emptyList()).isCommunityShelf())
    }

    @Test
    fun aTitleAlwaysGetsTheSameVinylColour() {
        assertEquals(vinylColourArgb("Christmas Hits"), vinylColourArgb("Christmas Hits"))
        assertEquals(0xFF, vinylColourArgb("Any title") ushr 24)
    }

    @Test
    fun aShelfOfOnlyPlaylistsIsDrawnAsSleeves() {
        fun item(videoId: String?, browseId: String?) =
            ShelfItem(title = "x", subtitle = "", thumbnailUrl = null, videoId = videoId, browseId = browseId)
        val festive = HomeShelf(
            title = "Christmas Hits",
            subtitle = "FESTIVE WARM-UP",
            items = listOf(item(null, "VLRDCLAK5uy_one"), item(null, "VLPLtwo")),
        )
        assertTrue(festive.drawsSleeves())
        val albums = HomeShelf(title = "New albums", items = listOf(item(null, "MPREb_a"), item(null, "MPREb_b")))
        assertFalse(albums.drawsSleeves())
        val mixed = HomeShelf(title = "Mixed", items = listOf(item(null, "VLPLone"), item(null, "MPREb_b")))
        assertFalse(mixed.drawsSleeves())
        val songs = HomeShelf(title = "Songs", items = listOf(item("a", "VLPLone"), item("b", "VLPLtwo")))
        assertFalse(songs.drawsSleeves())
        assertFalse(HomeShelf(title = "One", items = listOf(item(null, "VLPLone"))).drawsSleeves())
    }

    @Test
    fun aTitlesOwnColourIsAlwaysOneOfTheChoices() {
        assertEquals(8, vinylColourChoices.distinct().size)
        for (title in listOf("Let It Be", "Christmas Hits", "", "日本語")) {
            assertTrue(title, vinylColourArgb(title) in vinylColourChoices)
        }
    }
}
