package com.dailyvox.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * One journal entry. Mirrors the iOS Core Data DiaryEntry closely enough that a
 * `.twin` export written by either platform can be read by the other -- that
 * portability promise is older than the Android port and outranks convenience.
 *
 * `valence` is -1..1 and drives the mood dot in Journal and the star colour in
 * the constellation. NULL means unread, not neutral: the lexicon matched no
 * word, or the entry is not in a language it can read ([com.dailyvox.app.system.Valence]).
 * Every surface leaves a null out rather than drawing it as 0. `entities` is the comma-joined output of the name detector,
 * kept denormalised because every read wants all of them and no query filters on
 * one alone.
 */
@Entity(tableName = "entries")
data class Entry(
    @PrimaryKey val id: String,
    val text: String,
    val createdAt: Long,
    val durationSec: Int,
    val valence: Float?,
    val entities: String = "",
    val sleepHours: Float? = null,
    val audioPath: String? = null,
    val photoPath: String? = null,
    /**
     * The user's OWN word for how the entry felt, never the detector's.
     * Kept separate from `valence` on purpose: the affect programme's whole
     * finding was that inferred emotion and self-reported emotion disagree, and
     * collapsing them into one column would destroy the only label with ground
     * truth in it -- the one that makes an N=20 cohort worth running.
     */
    val selfLabel: String? = null,

    /**
     * The mood the APP suggested from the words ([MoodSuggestion]), a canon key
     * or null. Its own column so it can never be mistaken for [selfLabel]: the
     * research export reads only that one, and nothing here writes a guess
     * into it.
     *
     * Kept after the user picks a label, so "suggested joy, chose joy" and
     * "suggested joy, chose sadness" stay tellable apart. Cleared when the
     * user clears the mood, because "no mood" is then their answer.
     */
    val suggestedMood: String? = null,

    /**
     * Prosody, extracted from the recording. Null on text-only or unanalysable
     * entries — the engine's contract calls that `.unavailable` and folds
     * nothing, which is better than folding a zero and dragging the baseline.
     */
    val speakingRate: Float? = null,
    val pitchMean: Float? = null,
    val pitchVariability: Float? = null,
    val energyMean: Float? = null,
    val pauseRatio: Float? = null,
    val longPauseCount: Int? = null,

    /**
     * Ambient context: WHEN this was spoken. Free, needs no sensor and no
     * permission, and it is the signal the Insights day-of-week pattern already
     * derives by re-parsing timestamps on every read. Stored once instead.
     */
    val hourOfDay: Int? = null,
    val dayOfWeek: Int? = null,

    /**
     * Body context from Health Connect, captured when the entry was written.
     * All null unless the user turned Body signals on — the engine's
     * HealthSnapshot treats every field as independently optional for the same
     * reason: a phone with a pedometer but no wearable has steps and no HRV.
     */
    val hrvMs: Float? = null,
    val restingHrBpm: Float? = null,
    val stepsToday: Int? = null,

    /**
     * The language the words are in, as a BCP-47 tag, or null for unknown
     * (plan B-2). Spoken entries take the tag the recogniser was ASKED for --
     * the pack that produced the words, not the phone's locale. Typed and
     * imported text is classified on the phone by the platform TextClassifier
     * ([com.dailyvox.app.system.TextLanguage]), and stays null when it is not
     * confident.
     *
     * Null is a real answer and every reader must treat it as "unknown", never
     * as English: entries written before 1.3 have none, and are not guessed at
     * behind the user's back.
     */
    val language: String? = null,

    /**
     * Time capsule (1.5): the moment this entry opens, as epoch millis of the
     * local start of the chosen day, or null for an ordinary entry. Until then
     * the entry is SEALED, and every surface that reads words, moods or audio
     * skips it ([com.dailyvox.app.system.Sealed]). Hidden, not encrypted: the
     * row is the same row, and "Open early" is one confirmation away.
     */
    val opensOn: Long? = null,
) {
    /**
     * Words actually spoken. `text.split(" ").size` returns **1** for an empty
     * string, so an untranscribed entry reported "1 WORDS" and a pace of
     * 1-over-duration wpm. Counting non-blank tokens is the only version that
     * is right for both cases.
     */
    val wordCount: Int
        get() = text.split(' ', '\n').count { it.isNotBlank() }

    /**
     * The microphone worked and the recogniser did not. There is audio and no
     * words. Rendered differently everywhere rather than shown as a blank card,
     * because a blank card looks like the app lost the entry — which is the
     * exact impression this whole path exists to avoid.
     */
    val isUntranscribed: Boolean
        get() = text.isBlank() && audioPath != null

    val entityList: List<String>
        get() = entities.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * The mood to show: the user's own label when there is one, otherwise the
     * app's suggestion. Every surface that draws it must also check
     * [moodIsSuggested] and mark the second case as a suggestion.
     */
    val mood: String?
        get() = selfLabel ?: suggestedMood

    /** True when [mood] is the app's guess rather than the user's choice. */
    val moodIsSuggested: Boolean
        get() = selfLabel == null && suggestedMood != null
}

@Dao
interface EntryDao {
    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Entry>>

    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    suspend fun allOnce(): List<Entry>

    /** Synchronous read, for the widget's broadcast thread only. */
    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    fun allBlocking(): List<Entry>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun byId(id: String): Entry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: Entry)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: String)

    /**
     * Remove the demo journal from installs that already received it.
     *
     * Matched on the FULL text, exactly, against the fixed corpus in
     * [DummyData] -- not on a date range, not on "everything before first
     * launch", and not on a flag that was never written. Those alternatives all
     * risk taking a real entry with them, and this table is somebody's diary.
     * A person cannot accidentally dictate one of these paragraphs verbatim.
     */
    @Query("DELETE FROM entries WHERE text IN (:texts)")
    suspend fun deleteByTexts(texts: List<String>): Int

    @Query("SELECT COUNT(*) FROM entries")
    suspend fun count(): Int

    /**
     * Search by meaning is the design's phrasing and the eventual engine call.
     * Until the embedder is wired this is content-word overlap, which is the
     * SAME lexical leg the iOS retriever already blends at 60% weight -- so it is
     * a real subset of the shipped behaviour, not a stub pretending to be one.
     */
    @Query("SELECT * FROM entries WHERE text LIKE '%' || :q || '%' OR entities LIKE '%' || :q || '%' ORDER BY createdAt DESC")
    fun search(q: String): Flow<List<Entry>>
}

/**
 * Version 7 (1.5) adds `opensOn` (time capsule; nullable, never backfilled)
 * and the `mood_checkins` table. See MIGRATION_6_7.
 *
 * Version 6 adds `language` (plan B-2). Nullable and not backfilled: an entry
 * from before 1.3 has no record of what the recogniser was asked for, and a
 * guess written into the column would be indistinguishable from a fact.
 *
 * Version 5 makes valence nullable (MIGRATION_4_5 rebuilds the table, which is
 * the only way SQLite drops a NOT NULL). Existing rows keep their number; the
 * ones the lexicon never actually read are cleared once at launch.
 *
 * Version 4 adds suggestedMood. Nullable, so every existing entry keeps no
 * suggestion -- old entries are not re-scored behind the user's back.
 *
 * Version 3 adds the Health Connect columns (hrvMs, restingHrBpm, stepsToday).
 * sleepHours already existed from v1.
 *
 * Version 2 adds prosody (speakingRate, pitchMean, pitchVariability, energyMean,
 * pauseRatio, longPauseCount) and ambient context (hourOfDay, dayOfWeek).
 *
 * The columns were added in v1's entity without touching this number, and Room
 * refused to open the database: "cannot verify the data integrity". Every
 * existing install crashed on launch. Bumping the number is only half the fix —
 * see MIGRATION_1_2, because the other half is not deleting anyone's diary.
 */
@Database(entities = [Entry::class, MoodCheckIn::class], version = 7, exportSchema = true)
abstract class DailyVoxDb : RoomDatabase() {
    abstract fun entries(): EntryDao
    abstract fun checkIns(): MoodCheckInDao
}

/**
 * One tap of "How's today?" (1.5): the user's own word for a day, with no
 * recording and no text. Its own table rather than a text-less entry, so old
 * builds, search, the Twin and the streak never see an empty entry.
 *
 * [day] is the LOCAL calendar day as ISO `yyyy-MM-dd`, unique, which is what
 * makes "at most one per day" a database fact rather than a hope: a time zone
 * or a DST change cannot turn one day into two keys. The backup writes it as
 * epoch millis of that day's local start, like every other Android date
 * ([com.dailyvox.app.system.Backup]). [mood] is a canon key ([com.dailyvox.app.system.SelfLabels]).
 */
@Entity(tableName = "mood_checkins", indices = [Index(value = ["day"], unique = true)])
data class MoodCheckIn(
    @PrimaryKey val id: String,
    val day: String,
    val mood: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface MoodCheckInDao {
    @Query("SELECT * FROM mood_checkins ORDER BY day DESC")
    fun observeAll(): Flow<List<MoodCheckIn>>

    @Query("SELECT * FROM mood_checkins ORDER BY day DESC")
    suspend fun allOnce(): List<MoodCheckIn>

    @Query("SELECT * FROM mood_checkins WHERE day = :day")
    suspend fun byDay(day: String): MoodCheckIn?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(checkIn: MoodCheckIn)

    @Query("DELETE FROM mood_checkins WHERE day = :day")
    suspend fun deleteDay(day: String)
}

/**
 * The app's Room row, as the engine's surfaces take it. The engine must not
 * know what the app persists, so every screen that asks the Twin something
 * converts here rather than handing over its own type.
 */
internal fun Entry.toChatEntry(): com.dailyvox.twin.ChatEntry {
    // The language the engine's gate reads this entry in (B-5): the stored
    // column, or for an entry from before 1.3, English when the text reads as
    // English and quiet when it does not -- the same split 1.2.1 made with its
    // valence filter, now made by the engine for every feature at once.
    val reading = com.dailyvox.app.system.ReadingLanguage.of(this)
    return com.dailyvox.twin.ChatEntry(
        id = id,
        createdAt = createdAt,
        text = text,
        // Null stays null: the engine leaves an unread entry out of every
        // mood figure instead of averaging it in as an "even" 0.
        valence = valence,
        // People only where names can be read. A German entry saved before
        // the gate existed can still carry every capitalised noun as a
        // "person"; the Twin's people and the "X lifts you" finding must not
        // count them.
        entities = com.dailyvox.app.system.ReadingLanguage.people(this),
        sleepHours = sleepHours,
        hourOfDay = hourOfDay,
        dayOfWeek = dayOfWeek,
        stepsToday = stepsToday,
        speakingRate = speakingRate,
        language = reading,
    )
}

/**
 * The row as word search reads it (B-9): the STORED language only, so the
 * engine tokenises each entry with its own stopwords and leaves out a language
 * its word search cannot read. An entry with no stored language is searched
 * as English tokens, exactly as before, so nothing a user could find in 1.2.1
 * drops out of search because the app now knows less than it guesses.
 */
internal fun Entry.toSearchEntry() = com.dailyvox.twin.ChatEntry(
    id = id,
    createdAt = createdAt,
    text = text,
    valence = valence,
    entities = entityList,
    language = language,
)
