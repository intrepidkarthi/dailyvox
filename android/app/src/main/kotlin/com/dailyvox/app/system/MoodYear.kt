package com.dailyvox.app.system

import com.dailyvox.app.data.Entry
import com.dailyvox.app.data.MoodCheckIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The mood check-in and the "Your year" calendar (1.5), as pure rules.
 *
 * The calendar shows only what the person said. Which mood a day shows, in
 * this order:
 *  1. that day's check-in;
 *  2. otherwise the mood the user chose on an entry that day (their own label,
 *     never the app's suggestion), the latest such entry winning;
 *  3. otherwise nothing: the day is blank.
 *
 * It is the user's own label, so it reads the same in every language. It is
 * not mood analysis, and no copy may call it that.
 */
object MoodYear {

    /** The canon key a stored label stands for, else the label (calm, tired). */
    fun key(mood: String): String = SelfLabels.canonical(mood) ?: mood

    /** ISO `yyyy-MM-dd`: how [MoodCheckIn.day] stores a local day. */
    fun dayKey(day: LocalDate): String = day.toString()

    fun dayOf(checkIn: MoodCheckIn): LocalDate? = runCatching { LocalDate.parse(checkIn.day) }.getOrNull()

    fun localDay(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /**
     * The local day nearest to [millis]: the day it falls in, or the next one
     * when it is past noon. A "start of day" written in one time zone and read
     * in another lands within twelve hours of the right midnight, so rounding
     * recovers the date that was meant (an iPhone's midnight in Bengaluru is
     * 18:30 the evening before in UTC).
     */
    fun nearestLocalDay(millis: Long, zone: ZoneId): LocalDate {
        val t = Instant.ofEpochMilli(millis).atZone(zone)
        return if (t.hour >= 12) t.toLocalDate().plusDays(1) else t.toLocalDate()
    }

    /**
     * One check-in per local day: a tap on a day that already has one replaces
     * its mood and keeps its id and createdAt, so a restore on the other phone
     * still sees one record.
     */
    fun checkIn(existing: MoodCheckIn?, mood: String, day: LocalDate, nowMillis: Long, newId: () -> String): MoodCheckIn =
        existing?.copy(mood = mood, updatedAt = nowMillis)
            ?: MoodCheckIn(id = newId(), day = dayKey(day), mood = mood, createdAt = nowMillis, updatedAt = nowMillis)

    /**
     * The mood each day shows. [entries] must already be [Sealed.readable]:
     * a sealed entry's mood is part of what is hidden.
     */
    fun dayMoods(checkIns: List<MoodCheckIn>, entries: List<Entry>, zone: ZoneId): Map<LocalDate, String> {
        val out = HashMap<LocalDate, String>()
        // Entries first, oldest to newest, so the latest chosen mood of a day
        // is the one left standing...
        entries.asSequence()
            .filter { !it.selfLabel.isNullOrBlank() }
            .sortedBy { it.createdAt }
            .forEach { out[localDay(it.createdAt, zone)] = it.selfLabel!! }
        // ...then the check-ins over the top of them.
        checkIns.forEach { c -> if (c.mood.isNotBlank()) dayOf(c)?.let { out[it] = c.mood } }
        return out
    }

    /**
     * Five tones, because the product has five fixed mood colours (MoodColors)
     * and they must not change with the theme. Two moods may share a tone; the
     * calendar's legend names them.
     */
    enum class Tone { BRIGHT, WARM, COOL, LOW, QUIET }

    fun tone(mood: String): Tone = when (key(mood).lowercase()) {
        "joy", "happy", "excited" -> Tone.BRIGHT
        "surprise", "calm", "grateful" -> Tone.WARM
        "sadness", "fear", "sad", "anxious", "tired" -> Tone.COOL
        "anger", "disgust", "angry" -> Tone.LOW
        else -> Tone.QUIET
    }

    /** The years the calendar can swipe to: the earliest with anything, to this one. */
    fun years(moods: Map<LocalDate, String>, entries: List<Entry>, today: LocalDate, zone: ZoneId): IntRange {
        val first = (moods.keys.map { it.year } + entries.map { localDay(it.createdAt, zone).year })
            .minOrNull() ?: today.year
        return minOf(first, today.year)..today.year
    }
}
