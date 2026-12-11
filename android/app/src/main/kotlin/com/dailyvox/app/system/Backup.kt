package com.dailyvox.app.system

import com.dailyvox.app.data.Entry
import com.dailyvox.app.data.MoodCheckIn
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * The JSON inside a backup (plain .json, or the .dvx [com.dailyvox.app.security.Vault]
 * seals), written and read in one place so both directions are tested.
 *
 * Android writes dates as epoch MILLISECONDS, as it always has, so a 1.4 phone
 * restores a 1.5 backup unchanged. iOS's JSONEncoder writes ISO-8601 strings
 * (`dateEncodingStrategy = .iso8601`, BackupService.swift). Every date this
 * reader takes accepts either form, which is what lets a backup made on an
 * iPhone restore here.
 *
 * 1.5 adds two optional keys, the contract shared with iOS 1.16:
 *  - `opensOn` on an entry: when a time capsule opens. Absent = not sealed.
 *  - top-level `moodCheckIns`: `[{ "id", "day", "mood", "createdAt", "updatedAt" }]`,
 *    `day` being the local start of the day.
 * An older build ignores both keys (and shows a capsule unsealed, which is
 * the accepted cost of restoring into an older version).
 */
object Backup {

    data class ImportedEntry(
        /** The file's id (iOS's UUID, or Android's from 1.5), or null for a 1.4 file. */
        val id: String?,
        val text: String,
        val createdAt: Long,
        val seconds: Int,
        val entities: String,
        val language: String?,
        /**
         * The user's own mood: iOS's `mood` unless it is only the app's
         * suggestion (iOS's rule: `mood == suggestedMood`), else the research
         * label `selfLabelEmotion`.
         */
        val selfLabel: String?,
        /** The app's suggestion, kept apart from the user's choice. */
        val suggestedMood: String?,
        val opensOn: Long?,
    )

    data class ImportedCheckIn(
        val id: String?,
        val day: LocalDate,
        val mood: String,
        val createdAt: Long,
        val updatedAt: Long,
    )

    data class Parsed(val entries: List<ImportedEntry>, val checkIns: List<ImportedCheckIn>)

    fun render(entries: List<Entry>, checkIns: List<MoodCheckIn>, zone: ZoneId): String = buildString {
        fun q(s: String) = JSONObject.quote(s)
        append("{\n  \"app\": \"DailyVox for Android\",\n  \"entries\": [\n")
        entries.forEachIndexed { i, e ->
            // `id` and the mood keys from 1.5, so iOS (which reads this shape
            // from 1.16) keeps one record per entry and the user's own mood.
            append("    {\"id\": ${q(e.id)}, \"date\": ${e.createdAt}, \"seconds\": ${e.durationSec}, ")
            append("\"valence\": ${e.valence}, \"entities\": ${q(e.entities)}, ")
            // Only when known. A reader that does not know a key ignores it.
            e.language?.let { append("\"language\": ${q(it)}, ") }
            e.selfLabel?.let { append("\"mood\": ${q(it)}, ") }
            // Written only when it differs from the choice: a reader (iOS, and
            // this file) takes `mood == suggestedMood` to mean "still a guess".
            e.suggestedMood?.takeIf { it != e.selfLabel }?.let { append("\"suggestedMood\": ${q(it)}, ") }
            SelfLabels.canonical(e.selfLabel)?.let { append("\"selfLabelEmotion\": ${q(it)}, ") }
            e.opensOn?.let { append("\"opensOn\": $it, ") }
            append("\"text\": ${q(e.text)}}")
            if (i < entries.size - 1) append(",")
            append("\n")
        }
        append("  ]")
        if (checkIns.isNotEmpty()) {
            append(",\n  \"moodCheckIns\": [\n")
            val rows = checkIns.mapNotNull { c ->
                val day = MoodYear.dayOf(c) ?: return@mapNotNull null
                "    {\"id\": ${q(c.id)}, \"day\": ${day.atStartOfDay(zone).toInstant().toEpochMilli()}, " +
                    "\"mood\": ${q(c.mood)}, \"createdAt\": ${c.createdAt}, \"updatedAt\": ${c.updatedAt}}"
            }
            append(rows.joinToString(",\n"))
            append("\n  ]")
        }
        append("\n}\n")
    }

    /** Throws on text that is not a JSON object; the caller says "not an export". */
    fun parse(json: String, zone: ZoneId): Parsed {
        val root = JSONObject(json)
        val entries = root.optJSONArray("entries")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val mood = o.optString("mood", "").takeIf { it.isNotBlank() }
                val suggested = o.optString("suggestedMood", "").takeIf { it.isNotBlank() }
                val chosen = mood?.takeIf { it != suggested }
                ImportedEntry(
                    id = o.optString("id", "").takeIf { it.isNotBlank() },
                    text = o.optString("text"),
                    createdAt = millis(o, "date") ?: 0L,
                    seconds = o.optInt("seconds", 0),
                    entities = o.optString("entities", ""),
                    language = TextLanguage.validTag(o.optString("language", ""))
                        ?: TextLanguage.validTag(o.optString("transcriptLocale", "")),
                    selfLabel = chosen ?: o.optString("selfLabelEmotion", "").takeIf { it.isNotBlank() },
                    suggestedMood = suggested,
                    opensOn = millis(o, "opensOn"),
                )
            }
        }.orEmpty()
        val checkIns = root.optJSONArray("moodCheckIns")?.let { arr -> checkIns(arr, zone) }.orEmpty()
        return Parsed(entries, checkIns)
    }

    private fun checkIns(arr: JSONArray, zone: ZoneId): List<ImportedCheckIn> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val mood = o.optString("mood", "").trim()
            val day = millis(o, "day") ?: return@mapNotNull null
            if (mood.isEmpty()) return@mapNotNull null
            val created = millis(o, "createdAt") ?: day
            ImportedCheckIn(
                id = o.optString("id", "").takeIf { it.isNotBlank() },
                day = MoodYear.nearestLocalDay(day, zone),
                mood = mood,
                createdAt = created,
                updatedAt = millis(o, "updatedAt") ?: created,
            )
        }

    /**
     * A date in either platform's encoding: a number of epoch milliseconds
     * (Android), or an ISO-8601 string (iOS: "2026-11-30T18:30:00Z", or with
     * an offset). Null when absent, null or unreadable.
     */
    fun millis(o: JSONObject, key: String): Long? {
        if (!o.has(key) || o.isNull(key)) return null
        return when (val v = o.opt(key)) {
            is Number -> v.toLong().takeIf { it != 0L }
            is String -> parseDate(v)
            else -> null
        }
    }

    internal fun parseDate(s: String): Long? {
        val t = s.trim()
        if (t.isEmpty()) return null
        t.toLongOrNull()?.let { return it.takeIf { n -> n != 0L } }
        return runCatching { Instant.parse(t).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(t).toInstant().toEpochMilli() }.getOrNull()
    }

    /**
     * Restoring check-ins: one per day, and when both sides have one the more
     * recently changed wins. Returns only the rows to write.
     */
    fun mergeCheckIns(existing: List<MoodCheckIn>, incoming: List<ImportedCheckIn>, newId: () -> String): List<MoodCheckIn> {
        val byDay = existing.associateBy { it.day }.toMutableMap()
        val out = LinkedHashMap<String, MoodCheckIn>()
        for (c in incoming.sortedBy { it.updatedAt }) {
            val key = MoodYear.dayKey(c.day)
            val have = byDay[key]
            if (have != null && have.updatedAt >= c.updatedAt) continue
            val row = MoodCheckIn(
                id = have?.id ?: c.id ?: newId(),
                day = key, mood = c.mood, createdAt = have?.createdAt ?: c.createdAt, updatedAt = c.updatedAt,
            )
            byDay[key] = row
            out[key] = row
        }
        return out.values.toList()
    }
}
