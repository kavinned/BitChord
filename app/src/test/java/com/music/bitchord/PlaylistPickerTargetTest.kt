package com.music.bitchord

import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.ui.enrichPlaylistMetadata
import com.music.bitchord.ui.youtubeVideoIdOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistPickerTargetTest {

    @Test
    fun `enrichPlaylistMetadata fills missing thumbnail and blank subtitle from library shelf`() {
        val targets = listOf(
            UserPlaylist("PL1", "Needs Art", "", null),
            UserPlaylist("PL2", "Has Own", "9 tracks", "https://own/art.jpg"),
            UserPlaylist("PL3", "Not In Library", "", null),
        )
        val libraryItems = listOf(
            ShelfItem("Needs Art", "Playlist • 12 songs", "https://lib/pl1.jpg", null, "VLPL1"),
            ShelfItem("Has Own", "Playlist • 99 songs", "https://lib/pl2.jpg", null, "VLPL2"),
        )

        assertEquals(
            listOf(
                UserPlaylist("PL1", "Needs Art", "Playlist • 12 songs", "https://lib/pl1.jpg"),
                UserPlaylist("PL2", "Has Own", "9 tracks", "https://own/art.jpg"),
                UserPlaylist("PL3", "Not In Library", "", null),
            ),
            enrichPlaylistMetadata(targets, libraryItems),
        )
    }

    @Test
    fun `youtubeVideoIdOrNull accepts YouTube ids and rejects source or device ids`() {
        assertEquals("dQw4w9WgXcQ", youtubeVideoIdOrNull(" dQw4w9WgXcQ "))
        assertNull(youtubeVideoIdOrNull(null))
        assertNull(youtubeVideoIdOrNull("   "))
        assertNull(youtubeVideoIdOrNull("src:addon1::track42"))
        assertNull(youtubeVideoIdOrNull("local:playlist:1"))
        assertNull(youtubeVideoIdOrNull("content://media/external/audio/1"))
        assertNull(youtubeVideoIdOrNull("file:///storage/emulated/0/a.flac"))
    }
}
