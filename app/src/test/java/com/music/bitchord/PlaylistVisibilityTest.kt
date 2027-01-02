package com.music.bitchord

import com.music.bitchord.data.PlaylistContentTag
import com.music.bitchord.data.classifyPlaylistContent
import com.music.bitchord.data.filterHiddenPlaylists
import com.music.bitchord.data.mergeHideablePlaylists
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.normalizePlaylistBrowseId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistVisibilityTest {

    private fun song(
        id: String,
        isVideo: Boolean = false,
        isPodcast: Boolean = false,
    ) = Song(
        videoId = id,
        title = "Track $id",
        artist = "Artist",
        thumbnailUrl = null,
        isVideo = isVideo,
        isPodcast = isPodcast,
    )

    @Test
    fun classifyPlaylistContent_handlesSongsVideosMixedEmptyAndPodcasts() {
        assertNull(classifyPlaylistContent(emptyList()))
        assertNull(classifyPlaylistContent(listOf(song("p1", isPodcast = true))))

        assertEquals(
            PlaylistContentTag.SONG,
            classifyPlaylistContent(listOf(song("s1"), song("s2"), song("v1", isVideo = true))),
        )
        assertEquals(
            PlaylistContentTag.VIDEO,
            classifyPlaylistContent(listOf(song("s1"), song("v1", isVideo = true), song("v2", isVideo = true))),
        )
        assertEquals(
            PlaylistContentTag.MIXED,
            classifyPlaylistContent(listOf(song("s1"), song("v1", isVideo = true))),
        )
        // Podcasts must not inflate songCount.
        assertEquals(
            PlaylistContentTag.VIDEO,
            classifyPlaylistContent(
                listOf(
                    song("s1"),
                    song("v1", isVideo = true),
                    song("v2", isVideo = true),
                    song("p1", isPodcast = true),
                    song("p2", isPodcast = true),
                    song("p3", isPodcast = true),
                ),
            ),
        )
    }

    @Test
    fun normalizePlaylistBrowseId_addsPrefixOnceAndTrims() {
        assertEquals("", normalizePlaylistBrowseId("   "))
        assertEquals("VLPL123", normalizePlaylistBrowseId("PL123"))
        assertEquals("VLPL123", normalizePlaylistBrowseId("  VLPL123  "))
    }

    @Test
    fun filterHiddenPlaylists_removesMatchingBrowseIds() {
        val a = UserPlaylist("PL_A", "A", "", null)
        val b = UserPlaylist("PL_B", "B", "", null)
        val filtered = filterHiddenPlaylists(listOf(a, b), setOf("VLPL_B"))
        assertEquals(listOf(a), filtered)
        assertEquals(listOf(a, b), filterHiddenPlaylists(listOf(a, b), emptySet()))
    }

    @Test
    fun mergeHideablePlaylists_dedupesExcludesLikedMusicAndKeepsOrphanedHiddenIds() {
        val libraryItems = listOf(
            ShelfItem("Liked Music", "Auto", null, null, "VLLM"),
            ShelfItem("Roadtrip", "12 songs", "thumb1", null, "VLPL_1"),
            ShelfItem("Album Not Playlist", "Album", null, null, "MPREb123"),
        )
        val pickerPlaylists = listOf(
            UserPlaylist("PL_1", "Roadtrip dup", "stale", null),
            UserPlaylist("PL_2", "Clips", "8 videos", "thumb2"),
        )
        val merged = mergeHideablePlaylists(
            libraryItems = libraryItems,
            pickerPlaylists = pickerPlaylists,
            hiddenBrowseIds = setOf("VLPL_ORPHAN", "VLLM"),
            excludedBrowseId = "VLLM",
        )
        assertEquals(
            listOf("VLPL_1", "VLPL_2", "VLPL_ORPHAN"),
            merged.map { it.browseId },
        )
        // Library entry wins metadata on collision.
        assertEquals("Roadtrip", merged[0].title)
        assertEquals("thumb1", merged[0].thumbnailUrl)
        // Orphaned hidden id gets fallback row so it stays unhideable.
        assertEquals("PL_ORPHAN", merged[2].title)
    }
}
