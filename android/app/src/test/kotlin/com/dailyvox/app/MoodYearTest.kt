package com.dailyvox.app

import com.dailyvox.app.data.Entry
import com.dailyvox.app.data.MoodCheckIn
import com.dailyvox.app.system.MoodYear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The calendar shows only what the person said, in a fixed order. */
class MoodYearTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(d: LocalDate, h: Int) = LocalDateTime.of(d, java.time.LocalTime.of(h, 0)).atZone(zone).toInstant().toEpochMilli()
    private val day = LocalDate.of(2026, 11, 30)
    private var seq = 0
    private fun entry(h: Int, label: String? = null, suggested: String? = null, d: LocalDate = day) =
        Entry(id = "e${seq++}", text = "words", createdAt = at(d, h), durationSec = 30, valence = null,
              selfLabel = label, suggestedMood = suggested)
    private fun checkIn(mood: String, d: LocalDate = day) =
        MoodCheckIn(id = "c${seq++}", day = MoodYear.dayKey(d), mood = mood, createdAt = 1, updatedAt = 1)

    @Test fun `a check-in beats every entry that day`() {
        val moods = MoodYear.dayMoods(listOf(checkIn("sadness")), listOf(entry(9, "joy"), entry(22, "anger")), zone)
        assertEquals("sadness", moods[day])
    }

    @Test fun `without a check-in the latest chosen entry mood wins`() {
        val moods = MoodYear.dayMoods(emptyList(), listOf(entry(22, "anger"), entry(9, "joy"), entry(23, null)), zone)
        assertEquals("anger", moods[day])
    }

    @Test fun `a suggestion is never shown`() {
        val moods = MoodYear.dayMoods(emptyList(), listOf(entry(9, null, suggested = "joy")), zone)
        assertNull(moods[day])
        assertFalse(moods.containsKey(day))
    }

    @Test fun `days are local days`() {
        // 00:30 in Kolkata is still the previous evening in UTC.
        val early = Entry(id = "x", text = "t", createdAt = at(day, 0) + 30 * 60_000, durationSec = 1,
                          valence = null, selfLabel = "fear")
        assertEquals("fear", MoodYear.dayMoods(emptyList(), listOf(early), zone)[day])
    }

    @Test fun `one check-in per day, a second tap replaces it`() {
        val first = MoodYear.checkIn(null, "joy", day, 100L) { "id-1" }
        assertEquals(MoodYear.dayKey(day), first.day)
        assertEquals(100L, first.createdAt)
        val second = MoodYear.checkIn(first, "sadness", day, 200L) { "id-2" }
        assertEquals("id-1", second.id)
        assertEquals("sadness", second.mood)
        assertEquals(100L, second.createdAt)
        assertEquals(200L, second.updatedAt)
    }

    @Test fun `the nearest local midnight recovers the intended day across zones`() {
        val ios = java.time.Instant.parse("2026-11-29T18:30:00Z").toEpochMilli()   // Kolkata midnight
        assertEquals(day, MoodYear.nearestLocalDay(ios, zone))
        assertEquals(day, MoodYear.nearestLocalDay(ios, ZoneId.of("Europe/Berlin")))
        // Beyond twelve hours' difference the nearest midnight is the other
        // one: the documented limit of a date written as an instant.
        assertEquals(day.minusDays(1), MoodYear.nearestLocalDay(ios, ZoneId.of("America/Los_Angeles")))
        assertEquals(day, MoodYear.nearestLocalDay(ios, ZoneId.of("UTC")))
    }

    @Test fun `every canon mood has a fixed colour tone, legacy words too`() {
        assertEquals(MoodYear.Tone.BRIGHT, MoodYear.tone("joy"))
        assertEquals(MoodYear.Tone.COOL, MoodYear.tone("sad"))     // legacy -> sadness
        assertEquals(MoodYear.Tone.LOW, MoodYear.tone("angry"))
        assertEquals(MoodYear.Tone.QUIET, MoodYear.tone("neutral"))
        assertEquals(MoodYear.Tone.WARM, MoodYear.tone("calm"))
        assertEquals(MoodYear.Tone.QUIET, MoodYear.tone("something-new"))
    }

    @Test fun `the years run from the first with anything to this one`() {
        val moods = mapOf(LocalDate.of(2024, 5, 1) to "joy")
        assertEquals(2024..2026, MoodYear.years(moods, emptyList(), day, zone))
        assertEquals(2026..2026, MoodYear.years(emptyMap(), emptyList(), day, zone))
    }
}
