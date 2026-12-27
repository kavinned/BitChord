package com.music.bitchord.ui.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory session toggle for keeping the screen awake while the player is open.
 * Never persisted to disk; reset when the host activity finishes or the process restarts.
 */
object PlayerKeepScreenOn {
    private val _sessionEnabled = MutableStateFlow(false)
    val sessionEnabled: StateFlow<Boolean> = _sessionEnabled.asStateFlow()

    fun toggle() {
        _sessionEnabled.update { !it }
    }

    fun reset() {
        _sessionEnabled.value = false
    }

    fun effective(
        lyricsOpen: Boolean,
        sessionEnabled: Boolean,
        persistedEnabled: Boolean,
    ): Boolean = lyricsOpen || sessionEnabled || persistedEnabled
}
