package com.neekhar.projectortvlauncher.jellyfin

import com.neekhar.projectortvlauncher.data.jellyfin.JellyfinTopShelfParser
import com.neekhar.projectortvlauncher.data.jellyfin.JfSessionDto
import com.neekhar.projectortvlauncher.data.jellyfin.TopShelfBadgeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JellyfinTopShelfParserTest {

    @Test
    fun parsesAndMergesResumeAndNextUpDeduplicatingIds() {
        val resumeJson = """
            {
              "Items": [
                {
                  "Id": "ep-101",
                  "Name": "Severance Finale",
                  "Type": "Episode",
                  "SeriesName": "Severance",
                  "ParentIndexNumber": 2,
                  "IndexNumber": 10,
                  "RunTimeTicks": 36000000000,
                  "ParentBackdropItemId": "series-1",
                  "ParentBackdropImageTags": ["btag1"],
                  "ImageTags": { "Primary": "ptag1" },
                  "UserData": {
                    "PlaybackPositionTicks": 18000000000,
                    "Played": false
                  }
                },
                {
                  "Id": "mov-202",
                  "Name": "Dune: Part Two",
                  "Type": "Movie",
                  "ProductionYear": 2024,
                  "OfficialRating": "PG-13",
                  "RunTimeTicks": 99600000000,
                  "BackdropImageTags": ["dune_bg"],
                  "UserData": {
                    "PlaybackPositionTicks": 24900000000,
                    "Played": false
                  }
                }
              ],
              "TotalRecordCount": 2
            }
        """.trimIndent()

        val nextUpJson = """
            {
              "Items": [
                {
                  "Id": "ep-101",
                  "Name": "Severance Finale",
                  "Type": "Episode",
                  "SeriesName": "Severance",
                  "ParentIndexNumber": 2,
                  "IndexNumber": 10
                },
                {
                  "Id": "ep-303",
                  "Name": "The Bear Next",
                  "Type": "Episode",
                  "SeriesName": "The Bear",
                  "ParentIndexNumber": 3,
                  "IndexNumber": 4,
                  "RunTimeTicks": 21000000000,
                  "ParentBackdropItemId": "series-bear",
                  "ParentBackdropImageTags": ["bear_bg"],
                  "ImageTags": { "Primary": "bear_ep" }
                }
              ]
            }
        """.trimIndent()

        val items = JellyfinTopShelfParser.parseAndMerge(
            serverUrl = "http://192.168.0.7:8096/",
            resumeJson = resumeJson,
            nextUpJson = nextUpJson,
        )

        assertEquals(3, items.size)

        val ep1 = items[0]
        assertEquals("ep-101", ep1.id)
        assertEquals("Severance", ep1.title)
        assertEquals("S02 · E10 · Severance Finale", ep1.subtitle)
        assertEquals(TopShelfBadgeKind.CONTINUE_WATCHING, ep1.badge)
        assertEquals(0.5f, ep1.progressFraction, 0.01f)
        assertEquals("30m left", ep1.remainingLabel)
        assertEquals(
            "http://192.168.0.7:8096/Items/series-1/Images/Backdrop?maxWidth=1280&quality=86&tag=btag1",
            ep1.backdropUrl,
        )
        assertEquals(
            "http://192.168.0.7:8096/Items/ep-101/Images/Primary?maxWidth=520&quality=86&tag=ptag1",
            ep1.thumbUrl,
        )

        val movie = items[1]
        assertEquals("Dune: Part Two", movie.title)
        assertEquals("2024 · PG-13 · 2h 46m", movie.subtitle)
        assertEquals(0.25f, movie.progressFraction, 0.01f)
        assertEquals("2h 5m left", movie.remainingLabel)

        val nextUp = items[2]
        assertEquals("ep-303", nextUp.id)
        assertEquals(TopShelfBadgeKind.UP_NEXT, nextUp.badge)
        assertEquals("S03 · E04 · The Bear Next", nextUp.subtitle)
        assertEquals("35m", nextUp.remainingLabel)
    }

    @Test
    fun cachedItemsRoundTripPreservesFields() {
        val original = JellyfinTopShelfParser.parseAndMerge(
            serverUrl = "http://192.168.0.7:8096",
            resumeJson = """{"Items":[{"Id":"m1","Name":"Interstellar","Type":"Movie","ProductionYear":2014,"RunTimeTicks":101400000000,"UserData":{"PlaybackPositionTicks":50700000000}}]}""",
            nextUpJson = "",
        )
        val encoded = JellyfinTopShelfParser.encodeCachedItems(original)
        val decoded = JellyfinTopShelfParser.decodeCachedItems(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun findLocalProjectorSessionPrefersJellyfinProjectorTvOnSameDevice() {
        val sessions = listOf(
            JfSessionDto(
                id = "sess-web",
                client = "Jellyfin Web",
                deviceName = "Chrome",
                deviceId = "web-1",
                userId = "u1",
                supportsRemoteControl = true,
            ),
            JfSessionDto(
                id = "sess-arc",
                client = "Jellyfin Projector TV",
                deviceName = "Lumio Arc 7",
                deviceId = "jptv-1234",
                userId = "u1",
                supportsRemoteControl = true,
            ),
        )

        val found = JellyfinTopShelfParser.findLocalProjectorSession(
            sessions = sessions,
            userId = "u1",
            localDeviceName = "Lumio Arc 7",
        )
        assertNotNull(found)
        assertEquals("sess-arc", found?.id)

        val none = JellyfinTopShelfParser.findLocalProjectorSession(
            sessions = listOf(sessions.first().copy(supportsRemoteControl = false)),
            userId = "u1",
            localDeviceName = "Lumio Arc 7",
        )
        assertNull(none)
    }

    @Test
    fun episodeAndRuntimeFormattingHandlesEdgeCases() {
        assertEquals("S01 · E05", JellyfinTopShelfParser.formatEpisodeCode(1, 5))
        assertEquals("E09", JellyfinTopShelfParser.formatEpisodeCode(null, 9))
        assertEquals("", JellyfinTopShelfParser.formatEpisodeCode(1, null))
        assertEquals("1h", JellyfinTopShelfParser.formatRuntime(36_000_000_000L))
        assertEquals("45m", JellyfinTopShelfParser.formatRuntime(27_000_000_000L))
        assertTrue(JellyfinTopShelfParser.parseItemsEnvelope("not-json").isEmpty())
    }
}
