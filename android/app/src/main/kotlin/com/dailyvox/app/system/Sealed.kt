package com.dailyvox.app.system

import com.dailyvox.app.data.Entry
import java.time.LocalDate
import java.time.ZoneId

/**
 * Time capsules (1.5): the ONE predicate for "this entry is sealed", and the
 * date math for when it opens.
 *
 * Sealed means nothing reads it. Every surface that shows or derives anything
 * from an entry's words, mood or audio -- search, Ask, the Twin and the engine,
 * Insights' mood curve and dot strip, the weekly recap, a week ago, on this
 * day, share cards, the widget, the Your year calendar, the reminder's quote,
 * the reflection, the research export -- takes [readable] of the table, never
 * the table. The Journal is the one place a sealed entry appears at all, and
 * there only as a locked card with no text, no mood and no audio.
 *
 * It is hidden, not time-locked: the row is an ordinary row and "Open early"
 * is one confirmation away. No copy anywhere may claim it cannot be opened.
 *
 * Kept on the streak and in exports: the streak means the person spoke that
 * day, which they did, and a backup that silently dropped sealed entries would
 * lose them on restore.
 */
object Sealed {

    /** True while [e] has an opening moment still in the future. */
    fun isSealed(e: Entry, nowMillis: Long): Boolean = e.opensOn?.let { it > nowMillis } == true

    /** Every entry a reader may read right now. */
    fun readable(all: List<Entry>, nowMillis: Long): List<Entry> =
        if (all.none { isSealed(it, nowMillis) }) all else all.filterNot { isSealed(it, nowMillis) }

    /** The choices "Seal it" offers. A specific date goes through [opensOn]. */
    enum class Span { ONE_MONTH, SIX_MONTHS, ONE_YEAR }

    /**
     * The local day a span lands on. `plusMonths` clamps, so 31 January plus
     * one month is the last day of February rather than an error, and 29
     * February plus a year is 28 February.
     */
    fun openingDay(span: Span, today: LocalDate): LocalDate = when (span) {
        Span.ONE_MONTH -> today.plusMonths(1)
        Span.SIX_MONTHS -> today.plusMonths(6)
        Span.ONE_YEAR -> today.plusYears(1)
    }

    /**
     * The stored moment for a local opening day: its start in [zone]. On a day
     * whose midnight does not exist (a DST jump at 00:00), `atStartOfDay` is
     * the first instant that does, so the capsule still opens on that date.
     */
    fun opensOn(day: LocalDate, zone: ZoneId): Long =
        day.atStartOfDay(zone).toInstant().toEpochMilli()

    fun opensOn(span: Span, today: LocalDate, zone: ZoneId): Long = opensOn(openingDay(span, today), zone)

    /**
     * The date a capsule says it opens on, read back in the zone the phone is
     * in now. Rounded to the NEAREST local midnight, so a capsule sealed in
     * Bengaluru and read in California still says the date it was sealed for
     * rather than the evening before.
     */
    fun openingDayOf(opensOn: Long, zone: ZoneId): LocalDate = MoodYear.nearestLocalDay(opensOn, zone)

    /** The earliest date the picker allows: tomorrow. Today is not a capsule. */
    fun earliestPick(today: LocalDate): LocalDate = today.plusDays(1)

    /** Whether a picked date may be used. */
    fun isValidPick(day: LocalDate, today: LocalDate): Boolean = day.isAfter(today)
}
