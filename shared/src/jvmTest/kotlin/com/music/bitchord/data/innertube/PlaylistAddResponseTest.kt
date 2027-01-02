package com.music.bitchord.data.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.security.MessageDigest
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaylistAddResponseTest {

    private fun obj(raw: String) = Json.parseToJsonElement(raw).jsonObject

    private fun sha1(input: String): String = MessageDigest.getInstance("SHA-1")
        .digest(input.toByteArray())
        .joinToString("") { "%02x".format(Locale.ROOT, it) }

    @Test
    fun `succeeded response parses videoId to setVideoId pairs`() {
        val response = obj(
            """
            {
              "status": "STATUS_SUCCEEDED",
              "playlistEditResults": [
                { "playlistEditVideoAddedResultData": { "videoId": "dQw4w9WgXcQ", "setVideoId": "SET123" } }
              ]
            }
            """,
        )

        val parsed = Innertube.parsePlaylistAddResponse(response)
        assertEquals(
            PlaylistAddResult.Added(
                setVideoIds = mapOf("dQw4w9WgXcQ" to "SET123"),
                addedVideoIds = setOf("dQw4w9WgXcQ"),
                skippedDuplicates = emptySet(),
                hasResultsArray = true,
            ),
            parsed,
        )
    }

    @Test
    fun `succeeded batch response distinguishes added and skipped duplicate entries`() {
        val response = obj(
            """
            {
              "status": "STATUS_SUCCEEDED",
              "playlistEditResults": [
                { "playlistEditVideoAddedResultData": { "videoId": "new1", "setVideoId": "SET1" } },
                { "playlistEditVideoSkippedResultData": { "videoId": "dup1", "reason": "DUPLICATE" } }
              ]
            }
            """,
        )

        val parsed = Innertube.parsePlaylistAddResponse(response)
        assertEquals(
            PlaylistAddResult.Added(
                setVideoIds = mapOf("new1" to "SET1"),
                addedVideoIds = setOf("new1"),
                skippedDuplicates = setOf("dup1"),
                hasResultsArray = true,
            ),
            parsed,
        )
    }

    @Test
    fun `succeeded response without playlistEditResults marks array absent`() {
        val parsed = Innertube.parsePlaylistAddResponse(obj("""{ "status": "STATUS_SUCCEEDED" }"""))
        val added = parsed as PlaylistAddResult.Added
        assertFalse(added.hasResultsArray)
        assertTrue(added.setVideoIds.isEmpty())
    }

    @Test
    fun `succeeded response with empty playlistEditResults marks array present`() {
        val parsed = Innertube.parsePlaylistAddResponse(
            obj("""{ "status": "STATUS_SUCCEEDED", "playlistEditResults": [] }"""),
        )
        val added = parsed as PlaylistAddResult.Added
        assertTrue(added.hasResultsArray)
        assertTrue(added.addedVideoIds.isEmpty())
    }

    @Test
    fun `single-track duplicate refusal toast parses as AlreadyInPlaylist`() {
        val response = obj(
            """
            {
              "status": "STATUS_FAILED",
              "actions": [
                {
                  "addToToastAction": {
                    "item": {
                      "notificationActionRenderer": {
                        "responseText": { "runs": [ { "text": "This track is already in the playlist" } ] },
                        "actionButton": {
                          "buttonRenderer": {
                            "command": {
                              "playlistEditEndpoint": {
                                "actions": [
                                  {
                                    "action": "ACTION_ADD_VIDEO",
                                    "addedVideoId": "dQw4w9WgXcQ",
                                    "dedupeOption": "DEDUPE_OPTION_SKIP"
                                  }
                                ]
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              ]
            }
            """,
        )

        assertEquals(PlaylistAddResult.AlreadyInPlaylist, Innertube.parsePlaylistAddResponse(response))
    }

    @Test
    fun `multi-track duplicate refusal dialog parses as AlreadyInPlaylist`() {
        val response = obj(
            """
            {
              "status": "STATUS_FAILED",
              "actions": [
                {
                  "confirmDialogEndpoint": {
                    "content": {
                      "confirmDialogRenderer": {
                        "cancelButton": {
                          "buttonRenderer": {
                            "command": {
                              "playlistEditEndpoint": {
                                "actions": [
                                  {
                                    "action": "ACTION_ADD_VIDEO",
                                    "addedVideoId": "dQw4w9WgXcQ",
                                    "dedupeOption": "DEDUPE_OPTION_DROP_DUPLICATE"
                                  }
                                ]
                              }
                            }
                          }
                        },
                        "confirmButton": {
                          "buttonRenderer": {
                            "command": {
                              "playlistEditEndpoint": {
                                "actions": [
                                  {
                                    "action": "ACTION_ADD_VIDEO",
                                    "addedVideoId": "dQw4w9WgXcQ",
                                    "dedupeOption": "DEDUPE_OPTION_SKIP"
                                  }
                                ]
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              ]
            }
            """,
        )

        assertEquals(PlaylistAddResult.AlreadyInPlaylist, Innertube.parsePlaylistAddResponse(response))
    }

    @Test
    fun `non-duplicate STATUS_FAILED still throws`() {
        assertFailsWith<IllegalStateException> {
            Innertube.parsePlaylistAddResponse(obj("""{ "status": "STATUS_FAILED", "actions": [] }"""))
        }
    }

    @Test
    fun `authorizationHeader signs legacy SAPISID and 1P and 3P cookies`() {
        val ts = 1_700_000_000L
        val origin = "https://music.youtube.com"
        val header = Innertube.authorizationHeader(
            cookieHeader = "SID=x; SAPISID=s0; __Secure-1PAPISID=s1; __Secure-3PAPISID=s3",
            origin = origin,
            timestampSeconds = ts,
        )
        assertEquals(
            "SAPISIDHASH ${ts}_${sha1("$ts s0 $origin")} " +
                "SAPISID1PHASH ${ts}_${sha1("$ts s1 $origin")} " +
                "SAPISID3PHASH ${ts}_${sha1("$ts s3 $origin")}",
            header,
        )
    }

    @Test
    fun `authorizationHeader falls back to 3PAPISID when legacy SAPISID is absent`() {
        val ts = 1_700_000_000L
        val origin = "https://music.youtube.com"
        val header = Innertube.authorizationHeader(
            cookieHeader = "__Secure-3PAPISID=s3",
            origin = origin,
            timestampSeconds = ts,
        )
        val expectedHash = sha1("$ts s3 $origin")
        assertEquals(
            "SAPISIDHASH ${ts}_$expectedHash SAPISID3PHASH ${ts}_$expectedHash",
            header,
        )
    }

    @Test
    fun `authorizationHeader handles 1PAPISID-only and empty cookies`() {
        val ts = 1_700_000_000L
        val origin = "https://music.youtube.com"
        assertEquals(
            "SAPISID1PHASH ${ts}_${sha1("$ts s1 $origin")}",
            Innertube.authorizationHeader("__Secure-1PAPISID=s1", origin, ts),
        )
        assertNull(Innertube.authorizationHeader("SID=abc; HSID=def", origin, ts))
    }
}
