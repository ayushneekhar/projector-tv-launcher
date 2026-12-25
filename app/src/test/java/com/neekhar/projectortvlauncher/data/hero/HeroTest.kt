package com.neekhar.projectortvlauncher.data.hero

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class HeroTest {
    private val item = MediaHero(F1_PACKAGE, "Replay", "", null, true, 100, 1000, 1000, 1.5f)
    private val schedule = parseSchedule("""
        {"MRData":{"RaceTable":{"Races":[{
          "round":"4","raceName":"Test GP","date":"2026-05-03","time":"12:00:00Z",
          "Circuit":{"circuitName":"Track","Location":{"country":"Italy"}},
          "FirstPractice":{"date":"2026-05-01","time":"09:00:00Z"},
          "Sprint":{"date":"2026-05-02","time":"10:00:00Z"},
          "SecondPractice":{"date":"bad"},
          "Qualifying":{"date":"2026-05-02","time":"13:00:00Z"}
        }]}}}
    """.trimIndent())

    @Test fun playbackStopsAndClamps() {
        assertEquals(400L, item.position(1200))
        assertEquals(1000L, item.position(9000))
        val stopped = item.inactive(1200)
        assertFalse(stopped.isPlaying)
        assertEquals(400L, stopped.position(9000))
        assertEquals(stopped, stopped.inactive(9000))
    }

    @Test fun parsesUtcSessionsSkippingMissingAndMalformedSlots() {
        assertEquals(listOf("FP1", "Sprint", "Qualifying", "Race"), schedule.map { it.name })
        assertEquals("Round 4 · Test GP", schedule.last().race)
        assertEquals("Track · Italy", schedule.last().venue)
        assertEquals(Instant.parse("2026-05-03T14:00:00Z").toEpochMilli(), schedule.last().end)
    }

    @Test fun activeSessionBeatsScheduleThenHistoryThenApp() {
        val state = HeroState(mapOf(F1_PACKAGE to item), setOf(F1_PACKAGE), schedule)
        val now = schedule.first().start
        assertEquals(HeroKind.MEDIA, state.select(F1_PACKAGE, now))
        val offline = state.copy(active = emptySet())
        assertEquals(HeroKind.GRAND_PRIX, offline.select(F1_PACKAGE, now))
        assertEquals(HeroKind.MEDIA, offline.select(F1_PACKAGE, schedule.last().end))
        assertEquals(HeroKind.APP, offline.select("other", now))
        assertEquals(HeroKind.OFF_SEASON, HeroState(schedule = schedule).select(F1_PACKAGE, schedule.last().end))
        assertEquals(HeroKind.APP, HeroState().select(F1_PACKAGE, now))
    }
}
