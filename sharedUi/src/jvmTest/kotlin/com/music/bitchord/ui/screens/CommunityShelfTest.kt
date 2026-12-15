package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.HomeShelf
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
}
