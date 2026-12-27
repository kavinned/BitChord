package com.music.bitchord.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlayerKeepScreenOnTest {
    @Before
    fun setUp() {
        PlayerKeepScreenOn.reset()
    }

    @Test
    fun `session starts off toggles cleanly and resets`() {
        assertFalse(PlayerKeepScreenOn.sessionEnabled.value)
        PlayerKeepScreenOn.toggle()
        assertTrue(PlayerKeepScreenOn.sessionEnabled.value)
        PlayerKeepScreenOn.toggle()
        assertFalse(PlayerKeepScreenOn.sessionEnabled.value)
        PlayerKeepScreenOn.toggle()
        PlayerKeepScreenOn.reset()
        assertFalse(PlayerKeepScreenOn.sessionEnabled.value)
    }

    @Test
    fun `effective is logical OR of lyrics session and persisted flags`() {
        for (lyrics in listOf(false, true)) {
            for (session in listOf(false, true)) {
                for (persisted in listOf(false, true)) {
                    assertEquals(
                        lyrics || session || persisted,
                        PlayerKeepScreenOn.effective(lyrics, session, persisted),
                    )
                }
            }
        }
    }

    @Test
    fun `closing lyrics keeps screen on while session or persisted is enabled`() {
        assertTrue(PlayerKeepScreenOn.effective(lyricsOpen = false, sessionEnabled = true, persistedEnabled = false))
        assertTrue(PlayerKeepScreenOn.effective(lyricsOpen = false, sessionEnabled = false, persistedEnabled = true))
        assertFalse(PlayerKeepScreenOn.effective(lyricsOpen = false, sessionEnabled = false, persistedEnabled = false))
    }
}
