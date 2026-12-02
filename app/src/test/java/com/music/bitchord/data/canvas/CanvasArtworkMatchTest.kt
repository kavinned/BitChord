package com.music.bitchord.data.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The match check the repository runs on every provider's answer.
 *
 * B-13: the Pathfinder search has no documented field for the track's own
 * name or artists, so it reports nulls. [CanvasArtwork.matches] reads a null
 * as "could not prove it" and skips that part of the check — the fix had the
 * response echo the request instead, which made the check compare the
 * question with itself and pass every time. REST still fills the fields in,
 * and those are still checked.
 */
class CanvasArtworkMatchTest {

    private fun clip(title: String? = null, artist: String? = null, album: String? = null) =
        CanvasArtwork(
            url = "https://cdn.example.com/canvas.mp4",
            title = title,
            artist = artist,
            album = album,
        )

    @Test
    fun `a hit that could not prove its metadata is let through`() {
        assertTrue(clip().matches("Song", "Artist", "Album"))
    }

    @Test
    fun `a hit naming another artist is refused`() {
        assertFalse(clip(title = "Song", artist = "Other Artist").matches("Song", "Artist", null))
    }

    /**
     * Apple tags every EP and single with the release format — "TUNNEL VISION
     * - EP" — while YouTube Music names the same release "TUNNEL VISION". The
     * exact comparison that guard runs rejected every Apple clip for a track
     * queued from YouTube, so its cover never animated.
     */
    @Test
    fun `a release-format suffix difference does not reject the album`() {
        assertTrue(clip(album = "TUNNEL VISION - EP").matches("Song", "Artist", "TUNNEL VISION"))
        assertTrue(clip(album = "TUNNEL VISION").matches("Song", "Artist", "TUNNEL VISION - EP"))
        assertTrue(clip(album = "GOTCHA - Single").matches("Song", "Artist", "GOTCHA"))
    }

    @Test
    fun `a different album is still refused with the suffix rule`() {
        assertFalse(clip(album = "IVE SECRET - EP").matches("Song", "Artist", "TUNNEL VISION"))
    }

    @Test
    fun `ligatures fold so nævis reads as naevis`() {
        assertEquals("naevis", "nævis".normalizeForMatch())
        assertEquals("oeuvre", "Œuvre".normalizeForMatch())
        assertEquals("strasse", "Straße".normalizeForMatch())
        assertEquals("bjork o", "Björk Ø".normalizeForMatch())
        assertEquals("lodz", "Łódź".normalizeForMatch())
        assertEquals("dorde", "Đorđe".normalizeForMatch())
    }

    @Test
    fun `aespa feat nævis matches the ascii title and the bare title`() {
        val apple = clip(
            title = "Welcome To MY World (feat. nævis)",
            artist = "aespa",
            album = "MY WORLD - The 3rd Mini Album - EP",
        )
        assertTrue(apple.matches("Welcome To MY World (feat. naevis)", "aespa", "MY WORLD"))
        assertTrue(apple.matches("Welcome To MY World", "aespa", "MY WORLD"))
    }

    @Test
    fun `album containment either way is accepted`() {
        assertTrue(clip(album = "MY WORLD - The 3rd Mini Album - EP").matches("Song", "Artist", "MY WORLD"))
        assertTrue(clip(album = "MY WORLD").matches("Song", "Artist", "MY WORLD - The 3rd Mini Album - EP"))
    }

    @Test
    fun `a different title is still refused`() {
        assertFalse(clip(title = "Another Song", artist = "Artist").matches("Song Title", "Artist", null))
    }

    @Test
    fun `a title that normalises to nothing is not a free pass`() {
        assertFalse(clip(title = "안녕", artist = "Artist").matches("Song", "Artist", null))
    }

    @Test
    fun `artist stays strict`() {
        assertFalse(clip(artist = "aespa").matches("Song", "aespa, Other", null))
    }
}
