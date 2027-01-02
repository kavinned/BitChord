package com.music.bitchord.data.innertube

import com.music.bitchord.data.model.UserPlaylist
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AddToPlaylistTargetsParserTest {

    private fun parse(raw: String) = InnertubeParser.parseAddToPlaylistTargets(Json.parseToJsonElement(raw))

    @Test
    fun `parses playlistAddToOptionRenderer with simpleText, runs, thumbnails, and deduplicates`() {
        val raw = """
            {
              "contents": [
                {
                  "addToPlaylistRenderer": {
                    "playlists": [
                      {
                        "playlistAddToOptionRenderer": {
                          "playlistId": "PLone",
                          "title": { "simpleText": "Late Night" },
                          "shortBylineText": { "runs": [ { "text": "14 tracks" } ] },
                          "thumbnailRenderer": {
                            "musicThumbnailRenderer": {
                              "thumbnail": {
                                "thumbnails": [
                                  { "url": "https://img/small.jpg" },
                                  { "url": "https://img/large.jpg" }
                                ]
                              }
                            }
                          }
                        }
                      },
                      {
                        "playlistAddToOptionRenderer": {
                          "playlistId": "VLPLtwo",
                          "title": { "runs": [ { "text": "Gym " }, { "text": "Mix" } ] },
                          "subtitle": { "simpleText": "Private" },
                          "thumbnail": {
                            "thumbnails": [ { "url": "https://img/plain.jpg" } ]
                          }
                        }
                      },
                      {
                        "playlistAddToOptionRenderer": {
                          "playlistId": "PLone",
                          "title": { "simpleText": "Duplicate Should Be Ignored" }
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """

        assertEquals(
            listOf(
                UserPlaylist(
                    playlistId = "PLone",
                    title = "Late Night",
                    subtitle = "14 tracks",
                    thumbnailUrl = "https://img/large.jpg",
                ),
                UserPlaylist(
                    playlistId = "PLtwo",
                    title = "Gym Mix",
                    subtitle = "Private",
                    thumbnailUrl = "https://img/plain.jpg",
                ),
            ),
            parse(raw),
        )
    }

    @Test
    fun `falls back to serviceEndpoint playlistId when top-level playlistId is absent`() {
        val raw = """
            {
              "addToPlaylistRenderer": {
                "contents": [
                  {
                    "playlistAddToOptionRenderer": {
                      "title": { "runs": [ { "text": "Road Trip" } ] },
                      "serviceEndpoint": {
                        "playlistEditEndpoint": { "playlistId": "PLroad" }
                      }
                    }
                  }
                ]
              }
            }
        """

        assertEquals(
            listOf(
                UserPlaylist(
                    playlistId = "PLroad",
                    title = "Road Trip",
                    subtitle = "",
                    thumbnailUrl = null,
                ),
            ),
            parse(raw),
        )
    }

    @Test
    fun `excludes system auto playlists and explicitly non-editable rows`() {
        val raw = """
            {
              "contents": [
                {
                  "addToPlaylistRenderer": {
                    "playlists": [
                      { "playlistAddToOptionRenderer": { "playlistId": "LM", "title": { "simpleText": "Liked Music" } } },
                      { "playlistAddToOptionRenderer": { "playlistId": "WL", "title": { "simpleText": "Watch Later" } } },
                      { "playlistAddToOptionRenderer": { "playlistId": "SE", "title": { "simpleText": "Episodes for Later" } } },
                      { "playlistAddToOptionRenderer": { "playlistId": "RDAMVMabc", "title": { "simpleText": "Mix" } } },
                      { "playlistAddToOptionRenderer": { "playlistId": "PLreadonly", "title": { "simpleText": "Read Only" }, "isEditable": false } },
                      { "playlistAddToOptionRenderer": { "playlistId": "PLnoedit", "title": { "simpleText": "No Edit" }, "canEdit": false } },
                      { "playlistAddToOptionRenderer": { "playlistId": "PLmine", "title": { "simpleText": "Mine" } } }
                    ]
                  }
                }
              ]
            }
        """

        assertEquals(
            listOf(UserPlaylist("PLmine", "Mine", "", null)),
            parse(raw),
        )
    }

    @Test
    fun `returns empty list when addToPlaylistRenderer exists with no editable playlists`() {
        val raw = """
            {
              "contents": [
                {
                  "addToPlaylistRenderer": {
                    "playlists": [
                      { "playlistAddToOptionRenderer": { "playlistId": "LM", "title": { "simpleText": "Liked Music" } } }
                    ]
                  }
                }
              ]
            }
        """

        assertEquals(emptyList(), parse(raw))
    }

    @Test
    fun `returns null when addToPlaylistRenderer is missing`() {
        assertNull(parse("""{ "contents": [] }"""))
        assertNull(parse("""{}"""))
    }
}
