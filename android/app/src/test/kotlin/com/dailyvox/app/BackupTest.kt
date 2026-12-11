package com.dailyvox.app

import com.dailyvox.app.data.Entry
import com.dailyvox.app.data.MoodCheckIn
import com.dailyvox.app.security.Vault
import com.dailyvox.app.system.Backup
import com.dailyvox.app.system.MoodYear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The backup's JSON, both directions (1.5). Robolectric for a real org.json.
 *
 * The fixture is a backup in the shape iOS's BackupService writes it: sorted
 * keys, ISO-8601 dates (`dateEncodingStrategy = .iso8601`), Core Data UUIDs,
 * and the 1.16 keys `opensOn` and `moodCheckIns`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {

    private val kolkata = ZoneId.of("Asia/Kolkata")
    private fun fixture(name: String) =
        javaClass.classLoader!!.getResourceAsStream("backup/$name")!!.bufferedReader().readText()

    @Test fun `an iPhone backup restores entries, capsules and check-ins`() {
        val p = Backup.parse(fixture("ios-1.16.json"), kolkata)

        assertEquals(3, p.entries.size)
        val walk = p.entries[0]
        assertEquals("6F1C2B8E-2C1D-4E52-9F3A-0B6E3A1D7C11", walk.id)
        assertEquals(Instant.parse("2026-11-28T15:42:10Z").toEpochMilli(), walk.createdAt)
        assertTrue(walk.text.startsWith("Long walk with Priya"))
        assertEquals("happy", walk.selfLabel)          // iOS's chosen mood is the user's
        assertEquals("joy", walk.suggestedMood)
        assertEquals("en-IN", walk.language)           // from transcriptLocale
        assertNull(walk.opensOn)

        val capsule = p.entries[1]
        assertEquals(Instant.parse("2027-11-28T18:30:00Z").toEpochMilli(), capsule.opensOn)
        assertEquals(LocalDate.of(2027, 11, 29), MoodYear.nearestLocalDay(capsule.opensOn!!, kolkata))
        assertNull(capsule.selfLabel)
        // iOS's rule: a mood equal to the suggestion is still only a suggestion.
        val quiet = p.entries[2]
        assertNull(quiet.selfLabel)
        assertEquals("calm", quiet.suggestedMood)

        assertEquals(2, p.checkIns.size)
        val first = p.checkIns[0]
        assertEquals(LocalDate.of(2026, 11, 29), first.day)   // iOS local midnight, Kolkata
        assertEquals("sadness", first.mood)
        assertEquals("5B0B9C7A-1111-4C1A-8D2E-7C1D2E3F4A55", first.id)
        assertEquals(Instant.parse("2026-11-29T09:00:00Z").toEpochMilli(), first.updatedAt)
        assertEquals(LocalDate.of(2026, 11, 30), p.checkIns[1].day)
    }

    @Test fun `the same iPhone backup restores to the same days in another time zone`() {
        // Within twelve hours of the zone it was written in, the nearest
        // midnight is the intended day (Kolkata to London is 5.5 hours).
        val p = Backup.parse(fixture("ios-1.16.json"), ZoneId.of("Europe/London"))
        assertEquals(listOf(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 11, 30)), p.checkIns.map { it.day })
    }

    @Test fun `an Android backup round-trips, sealed entries and check-ins included`() {
        val zone = ZoneId.of("Europe/Berlin")
        val entries = listOf(
            Entry(id = "a", text = "Ein \"Zitat\" und ein Komma, bitte.", createdAt = 1_764_500_000_000L, durationSec = 42,
                  valence = 0.25f, entities = "Anna,O'Brien", language = "de-DE", selfLabel = "joy"),
            Entry(id = "b", text = "Open me next year.", createdAt = 1_764_600_000_000L, durationSec = 0,
                  valence = null, opensOn = 1_796_000_000_000L),
        )
        val checkIns = listOf(
            MoodCheckIn(id = "c1", day = "2026-11-29", mood = "fear", createdAt = 10L, updatedAt = 20L),
        )
        val json = Backup.render(entries, checkIns, zone)
        org.json.JSONObject(json)   // valid JSON, even with quotes and apostrophes in it

        val p = Backup.parse(json, zone)
        assertEquals(2, p.entries.size)
        assertEquals(entries[0].text, p.entries[0].text)
        assertEquals(entries[0].createdAt, p.entries[0].createdAt)
        assertEquals(42, p.entries[0].seconds)
        assertEquals("Anna,O'Brien", p.entries[0].entities)
        assertEquals("de-DE", p.entries[0].language)
        assertEquals("joy", p.entries[0].selfLabel)
        assertEquals("a", p.entries[0].id)
        assertNull(p.entries[0].opensOn)
        assertEquals(1_796_000_000_000L, p.entries[1].opensOn)
        assertEquals(1, p.checkIns.size)
        assertEquals(LocalDate.of(2026, 11, 29), p.checkIns[0].day)
        assertEquals("fear", p.checkIns[0].mood)
        assertEquals("c1", p.checkIns[0].id)
        assertEquals(10L, p.checkIns[0].createdAt)
        assertEquals(20L, p.checkIns[0].updatedAt)

        // Android's own dates stay epoch milliseconds, which is what 1.4 reads.
        val o = org.json.JSONObject(json)
        assertEquals(entries[0].createdAt, o.getJSONArray("entries").getJSONObject(0).getLong("date"))
        assertEquals(
            LocalDate.of(2026, 11, 29).atStartOfDay(zone).toInstant().toEpochMilli(),
            o.getJSONArray("moodCheckIns").getJSONObject(0).getLong("day"),
        )
    }

    @Test fun `the round trip survives the encrypted container`() {
        val json = Backup.render(
            listOf(Entry(id = "a", text = "Sealed words.", createdAt = 5L, durationSec = 1, valence = null, opensOn = 99L)),
            listOf(MoodCheckIn("c", "2026-01-02", "joy", 1L, 2L)), ZoneId.of("UTC"))
        val back = Vault.decrypt(Vault.encrypt(json, "a long passphrase"), "a long passphrase")
        val p = Backup.parse(back, ZoneId.of("UTC"))
        assertEquals(99L, p.entries.single().opensOn)
        assertEquals(LocalDate.of(2026, 1, 2), p.checkIns.single().day)
    }

    @Test fun `a 1_4 backup imports unchanged`() {
        val old = """{"app": "DailyVox for Android", "entries": [
            {"date": 1764500000000, "seconds": 12, "valence": 0.1, "entities": "Sam", "language": "en-US", "text": "Old entry."},
            {"date": 1764500001000, "seconds": 0, "valence": null, "entities": "", "text": "Typed one."}
        ]}"""
        val p = Backup.parse(old, ZoneId.of("UTC"))
        assertEquals(2, p.entries.size)
        assertEquals(1764500000000L, p.entries[0].createdAt)
        assertEquals("Sam", p.entries[0].entities)
        assertTrue(p.entries.all { it.opensOn == null && it.selfLabel == null })
        assertTrue(p.checkIns.isEmpty())
    }

    @Test fun `a backup with no entries array is an empty restore, not a crash`() {
        val p = Backup.parse("""{"app": "something else"}""", ZoneId.of("UTC"))
        assertTrue(p.entries.isEmpty() && p.checkIns.isEmpty())
    }

    @Test fun `dates in either encoding, junk refused`() {
        assertEquals(1_000L, Backup.parseDate("1000"))
        assertEquals(Instant.parse("2026-01-01T00:00:00Z").toEpochMilli(), Backup.parseDate("2026-01-01T00:00:00Z"))
        assertEquals(Instant.parse("2026-01-01T00:00:00Z").toEpochMilli(), Backup.parseDate("2026-01-01T05:30:00+05:30"))
        assertNull(Backup.parseDate("next tuesday"))
        assertNull(Backup.parseDate(""))
    }

    @Test fun `restoring check-ins keeps one per day and the most recent change`() {
        val have = listOf(MoodCheckIn("mine", "2026-11-29", "joy", 1L, 500L))
        val incoming = listOf(
            Backup.ImportedCheckIn("old", LocalDate.of(2026, 11, 29), "anger", 1L, 100L),   // older: ignored
            Backup.ImportedCheckIn("new", LocalDate.of(2026, 11, 30), "fear", 1L, 100L),
            Backup.ImportedCheckIn("newer", LocalDate.of(2026, 11, 30), "joy", 1L, 300L),   // same day, later wins
        )
        val rows = Backup.mergeCheckIns(have, incoming) { "generated" }
        assertEquals(1, rows.size)
        assertEquals("2026-11-30", rows[0].day)
        assertEquals("joy", rows[0].mood)
        // A newer file row replaces mine but keeps my id, so the day stays one record.
        val replaced = Backup.mergeCheckIns(have, listOf(Backup.ImportedCheckIn("x", LocalDate.of(2026, 11, 29), "fear", 1L, 900L))) { "g" }
        assertEquals("mine", replaced.single().id)
        assertEquals("fear", replaced.single().mood)
    }
}
