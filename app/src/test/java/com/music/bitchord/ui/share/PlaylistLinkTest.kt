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

    @Test
    fun aYouTubeSongGetsALink() {
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", songLink("dQw4w9WgXcQ"))
        assertEquals("https://music.youtube.com/watch?v=a-B_c1d2e3F", songLink("a-B_c1d2e3F"))
    }

    @Test
    fun phoneAndNetworkFolderSongsGetNone() {
        assertNull(songLink(""))
        assertNull(songLink("content://media/external/audio/media/42"))
        assertNull(songLink("file:///storage/emulated/0/Music/song.mp3"))
        assertNull(songLink("smb://nas/Music/song.flac"))
        assertNull(songLink("https://dav.example/Music/song.flac"))
        assertNull(songLink("dQw4w9WgXcQ2"))
    }
}
