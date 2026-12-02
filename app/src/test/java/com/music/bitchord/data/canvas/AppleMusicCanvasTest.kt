package com.music.bitchord.data.canvas

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The parts of the Apple lookup that decide which hit is trusted. No network. */
class AppleMusicCanvasTest {

    private fun hit(
        name: String,
        artist: String = "aespa",
        album: String = "",
        durationMs: Long? = null,
        albumId: String = "1",
        inlineVideo: Boolean = false,
    ): JsonElement = Json.parseToJsonElement(
        buildString {
            append("""{"attributes":{"name":"${name}","artistName":"${artist}","albumName":"${album}",""")
            if (durationMs != null) append(""""durationInMillis":$durationMs,""")
            if (inlineVideo) {
                append(""""editorialVideo":{"motionDetailSquare":{"video":"https://cdn/inline.m3u8"}},""")
            }
            append(""""url":"https://music.apple.com/us/album/x/$albumId?i=9"}}""")
        },
    )

    private fun artwork(album: String) =
        CanvasArtwork("https://cdn/$album.m3u8", album = album, source = CanvasSource.APPLE)

    private val wantTitle = "Welcome To MY World (feat. naevis)"
    private val wantAlbum = "MY WORLD"

    // ---- durationAgrees ------------------------------------------------

    @Test
    fun `unknown or non-positive durations agree`() {
        assertTrue(AppleMusicCanvas.durationAgrees(null, 200_000))
        assertTrue(AppleMusicCanvas.durationAgrees(200_000, null))
        assertTrue(AppleMusicCanvas.durationAgrees(0L, 200_000))
        assertTrue(AppleMusicCanvas.durationAgrees(200_000, 0L))
        assertTrue(AppleMusicCanvas.durationAgrees(200_000, -1L))
    }

    @Test
    fun `duration tolerance is ten seconds inclusive`() {
        assertTrue(AppleMusicCanvas.durationAgrees(210_000, 200_000))
        assertTrue(AppleMusicCanvas.durationAgrees(190_000, 200_000))
        assertFalse(AppleMusicCanvas.durationAgrees(210_001, 200_000))
        assertFalse(AppleMusicCanvas.durationAgrees(189_999, 200_000))
    }

    // ---- editionScore --------------------------------------------------

    @Test
    fun `edition word on the hit only is penalised`() {
        assertEquals(-3, AppleMusicCanvas.editionScore("Song", "Song (Deluxe)"))
    }

    @Test
    fun `edition word on both sides is rewarded`() {
        assertEquals(5, AppleMusicCanvas.editionScore("Song (Deluxe)", "Song (Deluxe)"))
    }

    @Test
    fun `edition words count across name and album`() {
        assertEquals(5, AppleMusicCanvas.editionScore("Song Album Deluxe", "Song Album (Deluxe)"))
        assertEquals(-3, AppleMusicCanvas.editionScore("Song Album", "Song Album (Remastered)"))
    }

    @Test
    fun `edition words are whole tokens not substrings`() {
        assertEquals(0, AppleMusicCanvas.editionScore("Song", "Remixed Editorial Mixture Versions"))
    }

    // ---- pickFromHits --------------------------------------------------

    @Test
    fun `aespa feat nævis resolves through the album`() {
        val fetched = mutableListOf<String>()
        val found = AppleMusicCanvas.pickFromHits(
            listOf(
                hit(
                    "Welcome To MY World (feat. nævis)",
                    album = "MY WORLD - The 3rd Mini Album - EP",
                    durationMs = 206_920,
                    albumId = "42",
                ),
            ),
            wantTitle, "aespa", wantAlbum, 206_000,
        ) { id, _, _ ->
            fetched += id
            artwork("MY WORLD - The 3rd Mini Album - EP")
        }
        assertNotNull(found)
        assertEquals(listOf("42"), fetched)
    }

    @Test
    fun `inline motion artwork skips the album fetch`() {
        val found = AppleMusicCanvas.pickFromHits(
            listOf(hit("Song", album = "Album", inlineVideo = true)),
            "Song", "aespa", "Album", null,
        ) { _, _, _ -> error("should not fetch") }
        assertEquals("https://cdn/inline.m3u8", found?.url)
    }

    @Test
    fun `a top hit with the wrong duration falls through to the next`() {
        val fetched = mutableListOf<String>()
        val found = AppleMusicCanvas.pickFromHits(
            listOf(
                hit("Welcome To MY World", album = "MY WORLD", durationMs = 100_000, albumId = "1"),
                hit(
                    "Welcome To MY World",
                    album = "MY WORLD - The 3rd Mini Album - EP",
                    durationMs = 206_920,
                    albumId = "2",
                ),
            ),
            "Welcome To MY World", "aespa", wantAlbum, 206_000,
        ) { id, _, _ ->
            fetched += id
            artwork("MY WORLD - The 3rd Mini Album - EP")
        }
        assertNotNull(found)
        assertEquals(listOf("2"), fetched)
    }

    @Test
    fun `a top hit failing matches falls through to the next`() {
        val fetched = mutableListOf<String>()
        // Tied on score; the first carries another album, which matches() refuses.
        val found = AppleMusicCanvas.pickFromHits(
            listOf(
                hit("Welcome To MY World", album = "Greatest Hits", albumId = "1"),
                hit("Welcome To MY World", album = "", albumId = "2"),
            ),
            "Welcome To MY World", "aespa", wantAlbum, null,
        ) { id, _, _ ->
            fetched += id
            artwork("MY WORLD")
        }
        assertNotNull(found)
        assertEquals(listOf("2"), fetched)
    }

    @Test
    fun `a fetched album that fails matches falls through to the next hit`() {
        val fetched = mutableListOf<String>()
        val found = AppleMusicCanvas.pickFromHits(
            listOf(
                hit("Welcome To MY World", album = "MY WORLD", albumId = "1"),
                hit("Welcome To MY World", album = "MY WORLD - EP", albumId = "2"),
            ),
            "Welcome To MY World", "aespa", wantAlbum, null,
        ) { id, _, _ ->
            fetched += id
            if (id == "1") artwork("Totally Different Album") else artwork("MY WORLD - EP")
        }
        assertEquals("MY WORLD - EP", found?.album)
        assertEquals(listOf("1", "2"), fetched)
    }

    @Test
    fun `every hit rejected gives null`() {
        val found = AppleMusicCanvas.pickFromHits(
            listOf(hit("Welcome To MY World", album = "MY WORLD", durationMs = 100_000)),
            "Welcome To MY World", "aespa", wantAlbum, 206_000,
        ) { _, _, _ -> error("should not fetch") }
        assertNull(found)
    }

    // ---- score ---------------------------------------------------------

    @Test
    fun `an album that folds to nothing earns no album score`() {
        val hit = hit("Song", album = "MY WORLD") as kotlinx.serialization.json.JsonObject
        val without = AppleMusicCanvas.score(hit, "Song", "aespa", null)
        assertEquals(without, AppleMusicCanvas.score(hit, "Song", "aespa", "안녕"))
        assertEquals((without ?: 0) + 20, AppleMusicCanvas.score(hit, "Song", "aespa", "MY WORLD"))
    }

    // ---- albumForLookup ------------------------------------------------

    @Test
    fun `dirty subtitle albums are dropped`() {
        assertNull(CanvasRepository.albumForLookup("aespa • MY WORLD • 3:26"))
        assertNull(CanvasRepository.albumForLookup("aespa • MY WORLD • 12:05"))
    }

    @Test
    fun `clean albums are kept`() {
        assertEquals("MY WORLD", CanvasRepository.albumForLookup("MY WORLD"))
        assertEquals("Album • Deluxe", CanvasRepository.albumForLookup("Album • Deluxe"))
        assertNull(CanvasRepository.albumForLookup(null))
    }
}
