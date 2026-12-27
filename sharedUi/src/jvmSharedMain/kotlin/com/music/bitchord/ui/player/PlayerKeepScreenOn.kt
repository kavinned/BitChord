package com.music.bitchord.ui.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.keep_screen_on_disable
import com.music.bitchord.sharedui.resources.keep_screen_on_enable
import com.music.bitchord.ui.haptics.Haptic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.stringResource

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

@Composable
internal fun KeepScreenOnGlyph(
    enabled: Boolean,
    onToggle: () -> Unit,
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    CircleGlyph(
        icon = if (enabled) Icons.Rounded.Lightbulb else Icons.Outlined.Lightbulb,
        contentDescription = stringResource(
            if (enabled) Res.string.keep_screen_on_disable else Res.string.keep_screen_on_enable,
        ),
        onClick = onToggle,
        haptic = if (enabled) Haptic.ToggleOff else Haptic.ToggleOn,
        modifier = modifier.semantics {
            role = Role.Switch
            toggleableState = if (enabled) ToggleableState.On else ToggleableState.Off
        },
        showDisc = false,
        iconSize = iconSize,
    )
}
