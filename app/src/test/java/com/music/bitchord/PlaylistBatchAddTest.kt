package com.music.bitchord

import com.music.bitchord.data.innertube.PlaylistAddResult
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.classifyBatchAddResult
import com.music.bitchord.ui.completeOpenPlaylistSongs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistBatchAddTest {

    private fun song(id: String) = Song(
        videoId = id,
        title = "Track $id",
        artist = "Artist",
        thumbnailUrl = null,
    )

    @Test
    fun `AlreadyInPlaylist counts every song in chunk as already there`() {
        val result = classifyBatchAddResult(listOf("a", "b"), PlaylistAddResult.AlreadyInPlaylist)
        assertEquals(emptySet<String>(), result.addedVideoIds)
        assertEquals(2, result.alreadyThereCount)
    }

    @Test
    fun `Added with skippedDuplicates separates newly added from duplicates`() {
        val result = classifyBatchAddResult(
            chunkVideoIds = listOf("a", "b", "c"),
            result = PlaylistAddResult.Added(
                setVideoIds = mapOf("a" to "S1", "c" to "S3"),
                addedVideoIds = setOf("a", "c"),
                skippedDuplicates = setOf("b"),
                hasResultsArray = true,
            ),
        )
        assertEquals(setOf("a", "c"), result.addedVideoIds)
        assertEquals(1, result.alreadyThereCount)
    }

    @Test
    fun `Added with partial addedVideoIds counts omitted entries as already there`() {
        val result = classifyBatchAddResult(
            chunkVideoIds = listOf("a", "b", "c"),
            result = PlaylistAddResult.Added(
                setVideoIds = mapOf("a" to "S1"),
                addedVideoIds = setOf("a"),
                skippedDuplicates = emptySet(),
                hasResultsArray = true,
            ),
        )
        assertEquals(setOf("a"), result.addedVideoIds)
        assertEquals(2, result.alreadyThereCount)
    }

    @Test
    fun `Added with explicit empty results array counts all as already there`() {
        val result = classifyBatchAddResult(
            chunkVideoIds = listOf("a", "b"),
            result = PlaylistAddResult.Added(
                setVideoIds = emptyMap(),
                addedVideoIds = emptySet(),
                skippedDuplicates = emptySet(),
                hasResultsArray = true,
            ),
        )
        assertEquals(emptySet<String>(), result.addedVideoIds)
        assertEquals(2, result.alreadyThereCount)
    }

    @Test
    fun `Added with missing results array assumes chunk succeeded`() {
        val result = classifyBatchAddResult(
            chunkVideoIds = listOf("a", "b"),
            result = PlaylistAddResult.Added(
                setVideoIds = emptyMap(),
                addedVideoIds = emptySet(),
                skippedDuplicates = emptySet(),
                hasResultsArray = false,
            ),
        )
        assertEquals(setOf("a", "b"), result.addedVideoIds)
        assertEquals(0, result.alreadyThereCount)
    }

    @Test
    fun `completeOpenPlaylistSongs returns songs only when page has no continuation`() {
        val complete = DetailPage(
            browseId = "VLPL1",
            title = "Complete",
            subtitle = "",
            thumbnailUrl = null,
            songs = UiState.Success(listOf(song("a"))),
            continuation = null,
        )
        val partial = DetailPage(
            browseId = "VLPL2",
            title = "Partial",
            subtitle = "",
            thumbnailUrl = null,
            songs = UiState.Success(listOf(song("a"))),
            continuation = "NEXT_TOKEN",
        )

        assertEquals(listOf(song("a")), completeOpenPlaylistSongs(listOf(complete, partial), "VLPL1"))
        assertNull(completeOpenPlaylistSongs(listOf(complete, partial), "VLPL2"))
    }
}
