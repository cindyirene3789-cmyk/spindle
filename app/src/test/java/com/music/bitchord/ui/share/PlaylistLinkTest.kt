package com.music.bitchord.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistLinkTest {
    @Test
    fun publicPlaylistsAndAlbumsGetALink() {
        assertEquals("https://music.youtube.com/playlist?list=PLabc", playlistLink("VLPLabc"))
        assertEquals("https://music.youtube.com/playlist?list=OLAK5uy_x", playlistLink("OLAK5uy_x"))
        assertEquals("https://music.youtube.com/browse/MPREb_x1", playlistLink("MPREb_x1"))
    }

    @Test
    fun privateAndDeviceListsGetNone() {
        assertNull(playlistLink("VLLM"))
        assertNull(playlistLink("local:folder/Music"))
        assertNull(playlistLink("offline:liked"))
    }
}
