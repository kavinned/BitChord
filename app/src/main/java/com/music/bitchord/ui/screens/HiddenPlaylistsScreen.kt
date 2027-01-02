package com.music.bitchord.ui.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.PlaylistContentCache
import com.music.bitchord.data.PlaylistContentTag
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.classifyPlaylistContent
import com.music.bitchord.data.mergeHideablePlaylists
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Settings → Library → Hidden playlists.
 *
 * Shows owned and saved playlists (excluding Liked Music) so the user can
 * hide or unhide them from Library and the add-to-playlist picker. Fetches
 * page 1 of each playlist with bounded concurrency to tag whether its weight
 * leans Song, Video, or Mixed.
 */
@Composable
fun HiddenPlaylistsScreen(
    signedIn: Boolean,
    libraryState: UiState<LibraryPage>,
    pickerPlaylists: List<UserPlaylist>,
    playlistsLoading: Boolean,
    onLoadLibrary: () -> Unit,
    onLoadPlaylists: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val hiddenIds by AppSettings.hiddenPlaylists.collectAsStateWithLifecycle()
    val libraryItems = remember(libraryState) {
        (libraryState as? UiState.Success)?.data?.shelves
            ?.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
            ?.items.orEmpty()
    }
    val allPlaylists = remember(libraryItems, pickerPlaylists, hiddenIds) {
        mergeHideablePlaylists(libraryItems, pickerPlaylists, hiddenIds)
    }

    LaunchedEffect(signedIn) {
        if (!signedIn) return@LaunchedEffect
        onLoadPlaylists()
        if (libraryState !is UiState.Success) {
            onLoadLibrary()
        }
    }

    val tags = remember {
        mutableStateMapOf<String, PlaylistContentTag?>().apply {
            putAll(PlaylistContentCache.snapshot())
        }
    }
    val checkedIds = remember {
        mutableStateMapOf<String, Boolean>().apply {
            PlaylistContentCache.snapshot().keys.forEach { put(it, true) }
        }
    }
    var checking by remember { mutableStateOf(false) }

    val playlistIds = remember(allPlaylists) { allPlaylists.map { it.browseId } }
    LaunchedEffect(signedIn, playlistIds) {
        if (!signedIn) return@LaunchedEffect
        val pending = playlistIds.filter { id ->
            PlaylistContentCache.get(id) == null && checkedIds[id] != true
        }
        Log.d("BitChord", "hidden-scan all=${allPlaylists.size} pending=${pending.size} ids=$playlistIds")
        if (pending.isEmpty()) return@LaunchedEffect
        checking = true
        try {
            val semaphore = Semaphore(3)
            coroutineScope {
                pending.map { browseId ->
                    async {
                        semaphore.withPermit {
                            val result = YtMusicRepository.browseSongs(browseId).getOrNull() ?: run {
                                Log.d("BitChord", "hidden-tag $browseId failed")
                                return@withPermit
                            }
                            val tag = classifyPlaylistContent(result.songs)
                            val songsCount = result.songs.count { !it.isVideo && !it.isPodcast }
                            val videosCount = result.songs.count { it.isVideo }
                            val podcastsCount = result.songs.count { it.isPodcast }
                            Log.d(
                                "BitChord",
                                "hidden-tag $browseId total=${result.songs.size} song=$songsCount video=$videosCount podcast=$podcastsCount tag=$tag",
                            )
                            PlaylistContentCache.put(browseId, tag)
                            tags[browseId] = tag
                            checkedIds[browseId] = true
                        }
                    }
                }.awaitAll()
            }
        } finally {
            checking = false
        }
    }

    val hiddenList = remember(allPlaylists, hiddenIds) {
        allPlaylists.filter { it.browseId in hiddenIds }
    }
    val shownList = remember(allPlaylists, hiddenIds) {
        allPlaylists.filterNot { it.browseId in hiddenIds }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(R.string.hidden_playlists))

        when {
            !signedIn -> SettingsGroup {
                SettingsRow(
                    icon = SfIcons.VisibilityOff,
                    title = stringResource(R.string.not_signed_in),
                    subtitle = stringResource(R.string.hidden_playlists_sign_in),
                )
            }

            allPlaylists.isEmpty() && (playlistsLoading || libraryState is UiState.Loading) -> SettingsGroup {
                SettingsRow(
                    icon = SfIcons.PlaylistPlay,
                    title = stringResource(R.string.hidden_playlists_loading),
                )
            }

            allPlaylists.isEmpty() -> SettingsGroup {
                SettingsRow(
                    icon = SfIcons.PlaylistPlay,
                    title = stringResource(R.string.hidden_playlists_empty),
                )
            }

            else -> {
                if (hiddenList.isNotEmpty()) {
                    SettingsGroup(
                        header = stringResource(R.string.hidden_playlists_group_hidden),
                        footer = if (shownList.isEmpty()) stringResource(R.string.hidden_playlists_footer) else null,
                    ) {
                        hiddenList.forEachIndexed { index, playlist ->
                            if (index > 0) RowDivider()
                            HiddenPlaylistRow(
                                playlist = playlist,
                                hidden = true,
                                tag = tags[playlist.browseId],
                                isChecking = checking && checkedIds[playlist.browseId] != true,
                                onToggle = { AppSettings.setPlaylistHidden(playlist.browseId, it) },
                            )
                        }
                    }
                }

                if (shownList.isNotEmpty()) {
                    SettingsGroup(
                        header = stringResource(R.string.hidden_playlists_group_shown),
                        footer = stringResource(R.string.hidden_playlists_footer),
                    ) {
                        shownList.forEachIndexed { index, playlist ->
                            if (index > 0) RowDivider()
                            HiddenPlaylistRow(
                                playlist = playlist,
                                hidden = false,
                                tag = tags[playlist.browseId],
                                isChecking = checking && checkedIds[playlist.browseId] != true,
                                onToggle = { AppSettings.setPlaylistHidden(playlist.browseId, it) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HiddenPlaylistRow(
    playlist: UserPlaylist,
    hidden: Boolean,
    tag: PlaylistContentTag?,
    isChecking: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val tagLabel = when (tag) {
        PlaylistContentTag.SONG -> stringResource(R.string.playlist_tag_song)
        PlaylistContentTag.VIDEO -> stringResource(R.string.playlist_tag_video)
        PlaylistContentTag.MIXED -> stringResource(R.string.playlist_tag_mixed)
        null -> if (isChecking) stringResource(R.string.playlist_tag_checking) else null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!hidden) }
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val artShape = RoundedCornerShape(8.dp)
        if (playlist.thumbnailUrl != null) {
            AsyncImage(
                model = playlist.thumbnailUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(artShape)
                    .thumbnailBorder(artShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(artShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SfIcons.PlaylistPlay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (tagLabel != null) {
                    Spacer(Modifier.width(8.dp))
                    Badge(tagLabel)
                }
            }
            if (playlist.subtitle.isNotBlank()) {
                Text(
                    text = playlist.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        IosSwitch(
            checked = hidden,
            onCheckedChange = onToggle,
        )
    }
}
