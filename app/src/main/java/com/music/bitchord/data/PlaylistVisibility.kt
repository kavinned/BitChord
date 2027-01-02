package com.music.bitchord.data

import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import java.util.concurrent.ConcurrentHashMap

/** Page-1 content classification hint shown inside Settings → Hidden playlists. */
enum class PlaylistContentTag {
    SONG,
    VIDEO,
    MIXED,
}

/**
 * Classifies a playlist from its first page of rows.
 *
 * Podcasts are excluded from [songCount] so spoken-word episodes do not tip a
 * playlist toward [PlaylistContentTag.SONG]. Returns `null` when the sample has
 * neither songs nor videos (empty or podcast-only).
 */
fun classifyPlaylistContent(songs: List<Song>): PlaylistContentTag? {
    var songCount = 0
    var videoCount = 0
    for (song in songs) {
        when {
            song.isVideo -> videoCount++
            !song.isPodcast -> songCount++
        }
    }
    return when {
        songCount == 0 && videoCount == 0 -> null
        songCount > videoCount -> PlaylistContentTag.SONG
        videoCount > songCount -> PlaylistContentTag.VIDEO
        else -> PlaylistContentTag.MIXED
    }
}

/** Normalizes a raw playlist id (`PL…`) or browse id (`VLPL…`) to `VL…`. */
fun normalizePlaylistBrowseId(id: String): String {
    val trimmed = id.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.startsWith("VL")) trimmed else "VL$trimmed"
}

/** Removes playlists whose normalized browse id appears in [hiddenBrowseIds]. */
fun filterHiddenPlaylists(
    playlists: List<UserPlaylist>,
    hiddenBrowseIds: Set<String>,
): List<UserPlaylist> {
    if (hiddenBrowseIds.isEmpty()) return playlists
    return playlists.filterNot { it.browseId in hiddenBrowseIds }
}

/**
 * Builds the list managed in Settings → Hidden playlists by combining Library
 * playlists (owned + saved) with picker targets, excluding [excludedBrowseId]
 * (Liked Music). Any id still in [hiddenBrowseIds] that is absent from both
 * feeds gets a fallback row so the user can always unhide it.
 */
fun mergeHideablePlaylists(
    libraryItems: List<ShelfItem>,
    pickerPlaylists: List<UserPlaylist>,
    hiddenBrowseIds: Set<String>,
    excludedBrowseId: String = YtMusicRepository.LIKED_MUSIC,
): List<UserPlaylist> {
    val out = LinkedHashMap<String, UserPlaylist>()
    for (item in libraryItems) {
        val rawId = item.browseId?.trim() ?: continue
        if (!rawId.startsWith("VL") || rawId == excludedBrowseId) continue
        out.putIfAbsent(
            rawId,
            UserPlaylist(
                playlistId = rawId.removePrefix("VL"),
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
            ),
        )
    }
    for (playlist in pickerPlaylists) {
        val browseId = normalizePlaylistBrowseId(playlist.browseId)
        if (browseId.isEmpty() || browseId == excludedBrowseId) continue
        out.putIfAbsent(browseId, playlist)
    }
    for (hiddenId in hiddenBrowseIds) {
        val browseId = normalizePlaylistBrowseId(hiddenId)
        if (browseId.isEmpty() || browseId == excludedBrowseId) continue
        val playlistId = browseId.removePrefix("VL")
        out.putIfAbsent(
            browseId,
            UserPlaylist(
                playlistId = playlistId,
                title = playlistId,
                subtitle = "",
                thumbnailUrl = null,
            ),
        )
    }
    return out.values.toList()
}

/** Session-scoped cache for page-1 playlist tags so reopening Settings avoids refetching. */
object PlaylistContentCache {
    data class Entry(val tag: PlaylistContentTag?)

    private val entries = ConcurrentHashMap<String, Entry>()

    fun get(browseId: String): Entry? = entries[normalizePlaylistBrowseId(browseId)]

    fun put(browseId: String, tag: PlaylistContentTag?) {
        val key = normalizePlaylistBrowseId(browseId)
        if (key.isNotEmpty()) {
            entries[key] = Entry(tag)
        }
    }

    fun snapshot(): Map<String, PlaylistContentTag?> =
        entries.mapValues { it.value.tag }
}
