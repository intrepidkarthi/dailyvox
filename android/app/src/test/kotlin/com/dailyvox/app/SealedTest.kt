package com.dailyvox.app

import com.dailyvox.app.data.Entry
import com.dailyvox.app.data.MoodCheckIn
import com.dailyvox.app.data.Repo
import com.dailyvox.app.data.toSearchEntry
import com.dailyvox.app.system.Capsules
import com.dailyvox.app.system.MoodYear
import com.dailyvox.app.system.Resurface
import com.dailyvox.app.system.Sealed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Time capsules (1.5): the one predicate, the date math, and every pure
 * consumer fed the way its call site feeds it ([Sealed.readable] of the table).
 * A sealed entry carries a word ("zebra") and a name ("Ravi") nothing else in
 * the table has, so any surface that leaks it is caught by a string search.
 */
class SealedTest {

    private val zone = ZoneId.of("America/Los_Angeles")
    private fun at(y: Int, m: Int, d: Int, h: Int = 21, z: ZoneId = zone): Long =
        LocalDateTime.of(y, m, d, h, 0).atZone(z).toInstant().toEpochMilli()

    private var seq = 0
    private fun entry(text: String, at: Long, opensOn: Long? = null, label: String? = null, entities: String = "") =
        Entry(id = "e${seq++}", text = text, createdAt = at, durationSec = 40, valence = 0.5f,
              entities = entities, audioPath = "/a.m4a", selfLabel = label, opensOn = opensOn)

    // Wednesday 2026-12-16, 10:00 in LA.
    private val now = at(2026, 12, 16, 10)
    private val today = LocalDate.of(2026, 12, 16)

    private val secret = "I am writing to the zebra I will be next year. Ravi said yes tonight."

    /** One readable entry per day for three weeks, plus a sealed one a week ago and a year ago. */
    private fun table(): List<Entry> {
        val open = (1..21).map { back ->
            entry("Walked to the river after work and felt fine about it.",
                  LocalDateTime.of(today.minusDays(back.toLong()), java.time.LocalTime.of(21, 0)).atZone(zone).toInstant().toEpochMilli())
        }
        val opens = Sealed.opensOn(LocalDate.of(2027, 12, 9), zone)
        return open + listOf(
            entry(secret, at(2026, 12, 9), opensOn = opens, label = "joy", entities = "Ravi"),
            entry(secret, at(2025, 12, 16), opensOn = opens, label = "anger", entities = "Ravi"),
        )
    }

    // ── The predicate ───────────────────────────────────────────────────────

    @Test fun `an entry is sealed exactly until its opening moment`() {
        val opens = at(2027, 1, 1, 0)
        val e = entry("x", now, opensOn = opens)
        assertTrue(Sealed.isSealed(e, opens - 1))
        assertFalse(Sealed.isSealed(e, opens))
        assertFalse(Sealed.isSealed(e.copy(opensOn = null), now))
    }

    @Test fun `readable drops only the sealed`() {
        val t = table()
        val r = Sealed.readable(t, now)
        assertEquals(t.size - 2, r.size)
        assertTrue(r.none { "zebra" in it.text })
        // Nothing sealed: the same list back, not a copy.
        val open = t.filter { it.opensOn == null }
        assertTrue(Sealed.readable(open, now) === open)
    }

    // ── Date math ───────────────────────────────────────────────────────────

    @Test fun `spans land on the calendar date, clamped at month ends`() {
        val jan31 = LocalDate.of(2027, 1, 31)
        assertEquals(LocalDate.of(2027, 2, 28), Sealed.openingDay(Sealed.Span.ONE_MONTH, jan31))
        assertEquals(LocalDate.of(2028, 2, 29), Sealed.openingDay(Sealed.Span.ONE_MONTH, LocalDate.of(2028, 1, 31)))
        assertEquals(LocalDate.of(2027, 7, 31), Sealed.openingDay(Sealed.Span.SIX_MONTHS, jan31))
        assertEquals(LocalDate.of(2029, 2, 28), Sealed.openingDay(Sealed.Span.ONE_YEAR, LocalDate.of(2028, 2, 29)))
    }

    @Test fun `opens at local midnight, across a DST change`() {
        // LA springs forward 2027-03-14; a month from 2027-02-14 is that day.
        val ms = Sealed.opensOn(Sealed.Span.ONE_MONTH, LocalDate.of(2027, 2, 14), zone)
        val t = java.time.Instant.ofEpochMilli(ms).atZone(zone)
        assertEquals(LocalDate.of(2027, 3, 14), t.toLocalDate())
        assertEquals(0, t.hour)
        // Sealed the evening before, open the first minute of the day.
        val e = entry("x", now, opensOn = ms)
        assertTrue(Sealed.isSealed(e, at(2027, 3, 13, 23)))
        assertFalse(Sealed.isSealed(e, ms + 60_000))
    }

    @Test fun `a day whose midnight does not exist still opens that day`() {
        // Havana's clocks jumped 00:00 -> 01:00 on 2024-03-10.
        val havana = ZoneId.of("America/Havana")
        val ms = Sealed.opensOn(LocalDate.of(2024, 3, 10), havana)
        val t = java.time.Instant.ofEpochMilli(ms).atZone(havana)
        assertEquals(LocalDate.of(2024, 3, 10), t.toLocalDate())
        assertEquals(1, t.hour)
        assertEquals(LocalDate.of(2024, 3, 10), Sealed.openingDayOf(ms, havana))
    }

    @Test fun `the opening date reads the same after a flight of up to twelve hours' offset`() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val ms = Sealed.opensOn(LocalDate.of(2027, 6, 1), kolkata)
        // That instant is the evening of 31 May in London.
        val london = ZoneId.of("Europe/London")
        assertEquals(LocalDate.of(2027, 5, 31), MoodYear.localDay(ms, london))
        assertEquals(LocalDate.of(2027, 6, 1), Sealed.openingDayOf(ms, london))
        assertEquals(LocalDate.of(2027, 6, 1), Sealed.openingDayOf(ms, ZoneId.of("Pacific/Kiritimati")))
    }

    @Test fun `the picker allows tomorrow onwards only`() {
        assertEquals(today.plusDays(1), Sealed.earliestPick(today))
        assertFalse(Sealed.isValidPick(today, today))
        assertTrue(Sealed.isValidPick(today.plusDays(1), today))
    }

    // ── Consumers ───────────────────────────────────────────────────────────

    @Test fun `a week ago and on this day skip the sealed`() {
        val r = Sealed.readable(table(), now)
        val week = Resurface.weekAgo(r, now, zone)
        assertTrue(week != null && "zebra" !in week.excerpt)
        assertTrue(Resurface.onThisDay(r, now, zone).none { "zebra" in it.excerpt || "zebra" in it.entry.text })
        // And the unfiltered table WOULD have quoted it: the filter is what stops it.
        assertTrue(Resurface.onThisDay(table(), now, zone).any { "zebra" in it.entry.text })
    }

    @Test fun `the weekly recap counts and quotes no sealed entry`() {
        val r = Sealed.readable(table(), now)
        val recap = Resurface.recap(r, LocalDate.of(2026, 12, 6), zone)!!
        assertEquals(7, recap.entries)
        assertTrue(recap.line?.entry?.text?.contains("zebra") != true)
        assertTrue(recap.name != "Ravi")
    }

    @Test fun `search and Ask never find a sealed entry`() {
        val t = table()
        assertTrue(Repo.searchResults("zebra", t).isNotEmpty())   // it is findable when not filtered...
        assertTrue(Repo.searchResults("zebra", Sealed.readable(t, now)).isEmpty())   // ...and not when it is
        val hits = com.dailyvox.twin.Retrieval.retrieve("what did I tell the zebra?",
            Sealed.readable(t, now).map { it.toSearchEntry() })
        assertTrue(hits.none { id -> t.first { it.id == id.entryId }.text.contains("zebra") })
    }

    @Test fun `the engine is never handed a sealed entry`() {
        val fed = Sealed.readable(table(), now).map { it.toSearchEntry() }
        assertTrue(fed.none { "zebra" in it.text || "Ravi" in it.entities })
    }

    @Test fun `the calendar ignores a sealed entry's mood`() {
        val sealedDay = LocalDate.of(2026, 12, 9)
        val withAll = MoodYear.dayMoods(emptyList(), table(), zone)
        assertEquals("joy", withAll[sealedDay])
        val shown = MoodYear.dayMoods(emptyList<MoodCheckIn>(), Sealed.readable(table(), now), zone)
        assertNull(shown[sealedDay])
    }

    @Test fun `the reflection is never compared against a sealed entry`() {
        val saved = entry("Ravi came round for dinner and we talked for hours.", now, entities = "Ravi")
        val card = com.dailyvox.app.system.Reflection.of(saved, Sealed.readable(table(), now))
        assertEquals(0, card.personEarlier)
    }

    // ── Opened capsules on Today ────────────────────────────────────────────

    @Test fun `an opened capsule is on Today for its first week`() {
        val opensOn = Sealed.opensOn(today.minusDays(2), zone)
        val e = entry("Dear future me. Did you call Mum?", at(2025, 12, 14), opensOn = opensOn)
        val shown = Resurface.opened(listOf(e), now, zone)
        assertEquals(1, shown.size)
        assertEquals(LocalDate.of(2025, 12, 14), shown[0].recorded)
        assertEquals("Dear future me.", shown[0].excerpt?.substringBefore(" Did"))
        // Not before it opens, and not after its week.
        assertTrue(Resurface.opened(listOf(e.copy(opensOn = Sealed.opensOn(today.plusDays(1), zone))), now, zone).isEmpty())
        assertTrue(Resurface.opened(listOf(e.copy(opensOn = Sealed.opensOn(today.minusDays(7), zone))), now, zone).isEmpty())
    }

    // ── The notification ────────────────────────────────────────────────────

    @Test fun `the alarm is for the next capsule's morning, and each is announced once`() {
        val a = entry("a", now, opensOn = Sealed.opensOn(today.plusDays(3), zone))
        val b = entry("b", now, opensOn = Sealed.opensOn(today.plusDays(1), zone))
        val due = Capsules.nextDue(listOf(a, b), emptySet(), now, zone)!!
        val t = java.time.Instant.ofEpochMilli(due).atZone(zone)
        assertEquals(today.plusDays(1), t.toLocalDate())
        assertEquals(Capsules.NOTIFY_HOUR, t.hour)
        assertEquals(listOf(b), Capsules.dueNow(listOf(a, b), emptySet(), due, zone))
        assertTrue(Capsules.dueNow(listOf(a, b), setOf(b.id), due, zone).isEmpty())
        assertEquals(Capsules.dueAt(a.opensOn!!, zone), Capsules.nextDue(listOf(a, b), setOf(b.id), due, zone))
    }

    @Test fun `a capsule restored long after its date is not news`() {
        val old = entry("old", at(2020, 1, 1), opensOn = Sealed.opensOn(LocalDate.of(2021, 1, 1), zone))
        assertTrue(Capsules.dueNow(listOf(old), emptySet(), now, zone).isEmpty())
        assertNull(Capsules.nextDue(listOf(old), emptySet(), now, zone))
    }
}
