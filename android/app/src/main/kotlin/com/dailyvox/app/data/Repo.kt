package com.dailyvox.app.data

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.dailyvox.app.BuildConfig
import com.dailyvox.app.system.MoodSuggestion
import java.util.UUID


class Repo private constructor(private val db: DailyVoxDb, private val appContext: Context) {

    private fun suggest(text: String, language: String?, detect: () -> String?): String? = MoodSuggestion.offered(
        text, Lexicon.table, com.dailyvox.app.system.DailyQuestion.isPilot(appContext), language, detect)

    /**
     * Everything the app derives from an entry's words, read in the language
     * the engine's gate is told the words are in (B-5). [language] is what
     * the column will hold; when it is null, the on-device TextClassifier is
     * the fallback ([ReadingLanguage]) -- asked at most once, only for text
     * that does not already read as English, and never written to the column.
     */
    private class Derived(val valence: Float?, val entities: List<String>, val suggestion: String?)

    private fun derive(text: String, language: String?, corpus: List<String>): Derived {
        var asked = false
        var answer: String? = null
        val detect = { if (!asked) { asked = true; answer = detectLanguage(text) }; answer }
        val reading = com.dailyvox.app.system.ReadingLanguage.of(language, text, detect)
        return Derived(
            valence = com.dailyvox.app.system.Valence.of(text, Lexicon.table, reading),
            // German capitalises every noun and a caseless script has no
            // capitals: the engine's detector is quiet for both.
            entities = com.dailyvox.twin.NameDetector.detect(text, corpus = corpus, language = reading),
            suggestion = suggest(text, reading) { null },
        )
    }

    fun observeAll(): Flow<List<Entry>> = db.entries().observeAll()
    /**
     * Content-word overlap, ranked. Not embeddings yet -- but it IS the lexical
     * leg the iOS hybrid retriever already weights at 60%, so the "search by
     * meaning" label describes a real subset of shipped behaviour rather than
     * something the code does not do. Substring matching, which this replaces,
     * missed "nervous" for a query of "anxious about Sarah" while matching any
     * entry containing the letters in sequence.
     */
    fun search(q: String): Flow<List<Entry>> = db.entries().observeAll().map { all ->
        // Sealed entries are not searchable until they open (1.5).
        searchResults(q, com.dailyvox.app.system.Sealed.readable(all, System.currentTimeMillis()))
    }
    fun allBlocking(): List<Entry> = db.entries().allBlocking()
    suspend fun byId(id: String) = db.entries().byId(id)

    /**
     * Re-analyses the corrected text so the Twin learns from the fix, not the flub.
     *
     * [language] is the recogniser tag when the text came from transcribing
     * the saved audio later. Otherwise a spoken entry keeps the language it was
     * recorded in (a corrected word is still that language), and a typed one
     * is classified again, because the user may have rewritten it entirely.
     */
    suspend fun updateText(id: String, text: String, language: String? = null) = withContext(Dispatchers.IO) {
        db.entries().byId(id)?.let {
            val lang = language
                ?: if (isTyped(it.audioPath, it.durationSec)) detectLanguage(text) else it.language
            val derived = derive(text, lang, corpus = listOf(text))
            db.entries().upsert(
                it.copy(
                    text = text,
                    valence = derived.valence,
                    language = lang,
                    entities = derived.entities.joinToString(","),
                    suggestedMood = resuggest(it, derived.suggestion),
                )
            )
        }
    }

    /**
     * The user's own label, or null to clear the mood. Clearing also drops the
     * app's suggestion: "no mood" is an answer, and a guess reappearing in its
     * place would overrule it.
     */
    suspend fun setSelfLabel(id: String, label: String?) {
        db.entries().byId(id)?.let { db.entries().upsert(withLabel(it, label)) }
    }

    /**
     * Seal an entry until [opensOn], or open it now with null (1.5's "Open
     * early"). Only the column changes: nothing about the entry is rewritten.
     */
    suspend fun setOpensOn(id: String, opensOn: Long?) {
        db.entries().byId(id)?.let { db.entries().upsert(it.copy(opensOn = opensOn)) }
    }

    fun observeCheckIns(): Flow<List<MoodCheckIn>> = db.checkIns().observeAll()
    suspend fun checkInsOnce(): List<MoodCheckIn> = db.checkIns().allOnce()

    /**
     * Today's mood check-in: one per local day ([com.dailyvox.app.system.MoodYear.checkIn]),
     * a second tap replacing the first, null removing it.
     */
    suspend fun checkIn(day: java.time.LocalDate, mood: String?) = withContext(Dispatchers.IO) {
        val key = com.dailyvox.app.system.MoodYear.dayKey(day)
        if (mood == null) { db.checkIns().deleteDay(key); return@withContext }
        db.checkIns().upsert(
            com.dailyvox.app.system.MoodYear.checkIn(
                db.checkIns().byDay(key), mood, day, System.currentTimeMillis()) { UUID.randomUUID().toString() }
        )
    }

    suspend fun attachPhoto(id: String, path: String?) {
        db.entries().byId(id)?.let { db.entries().upsert(it.copy(photoPath = path)) }
    }

    /**
     * Import from a DailyVox JSON export -- either platform's.
     *
     * Deliberately ADDITIVE, never replacing. An import that wipes the journal
     * to match a file is one mis-tap from destroying twenty years of diary, and
     * the recovery story for that is nothing. Duplicates are filtered on
     * (timestamp, text) rather than id, because the iOS export writes Core Data
     * UUIDs this database has never seen.
     */
    suspend fun importJson(json: String): Int = withContext(Dispatchers.IO) {
        // Either platform's dates (epoch millis here, ISO-8601 from iOS): see Backup.
        val parsed = com.dailyvox.app.system.Backup.parse(json, java.time.ZoneId.systemDefault())
        val all = db.entries().allOnce()
        val existing = all.map { it.createdAt to it.text }.toMutableSet()
        val ids = all.map { it.id }.toMutableSet()
        var added = 0
        for (o in parsed.entries) {
            val text = o.text
            val at = o.createdAt
            // Idempotent: the same id, or (for a file with no ids) the same
            // moment and words, is already here.
            if (text.isBlank() || at == 0L || (at to text) in existing || (o.id != null && o.id in ids)) continue
            existing += at to text
            val id = o.id ?: UUID.randomUUID().toString()
            ids += id
            // The file's own tag when it has one (this app's export, or iOS's
            // transcriptLocale); otherwise classify the text.
            val lang = o.language ?: detectLanguage(text)
            db.entries().upsert(
                Entry(
                    id = id,
                    text = text,
                    createdAt = at,
                    durationSec = o.seconds,
                    // Recompute rather than trust the file: a valence written by
                    // iOS came from a different lexicon, and mixing two scales in
                    // one mood curve would make the chart quietly meaningless.
                    // Read in the entry's language, like a new entry (B-5).
                    valence = com.dailyvox.app.system.Valence.of(text, Lexicon.table, lang),
                    entities = o.entities,
                    language = lang,
                    // The user's own word for it travels; a guess never does.
                    selfLabel = o.selfLabel,
                    suggestedMood = o.suggestedMood,
                    // A capsule stays a capsule across a restore (1.5).
                    opensOn = o.opensOn,
                )
            )
            added++
        }
        com.dailyvox.app.system.Backup.mergeCheckIns(db.checkIns().allOnce(), parsed.checkIns) {
            UUID.randomUUID().toString()
        }.forEach { db.checkIns().upsert(it) }
        added
    }
    suspend fun delete(id: String) = db.entries().delete(id)

    suspend fun add(
        text: String,
        durationSec: Int,
        audioPath: String? = null,
        body: com.dailyvox.app.body.BodySignals.Snapshot? = null,
        /** The tag the recogniser was asked for, for a spoken entry. Ignored for typed text. */
        spokenLanguage: String? = null,
        /** Seal it until then (1.5); null for an ordinary entry. */
        opensOn: Long? = null,
    ) = withContext(Dispatchers.IO) {
        val language = entryLanguage(audioPath, durationSec, spokenLanguage) { detectLanguage(text) }
        val derived = derive(text, language, corpus = db.entries().allOnce().map { it.text })
        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }

        // Decoding and analysing the audio takes a few hundred ms, so it happens
        // here on IO rather than on the way to the UI. An entry must never wait
        // on its own prosody: if extraction fails the entry still saves, minus
        // the numbers.
        val prosody = audioPath
            ?.let { java.io.File(it) }
            ?.takeIf { it.exists() }
            ?.let {
                runCatching {
                    com.dailyvox.app.audio.AudioDecoder.toPcm(it)?.let { (pcm, rate) ->
                        com.dailyvox.twin.Prosody.analyse(pcm, rate, text.split(" ").size)
                    }
                }.getOrNull()
            }
            ?.takeIf { it.available }

        val entry = Entry(
            id = UUID.randomUUID().toString(),
            text = text,
            createdAt = now,
            durationSec = durationSec,
            valence = derived.valence,
            entities = derived.entities.joinToString(","),
            audioPath = audioPath,
            speakingRate = prosody?.speakingRate?.toFloat(),
            pitchMean = prosody?.pitchMean?.toFloat(),
            pitchVariability = prosody?.pitchVariability?.toFloat(),
            energyMean = prosody?.energyMean?.toFloat(),
            pauseRatio = prosody?.pauseRatio?.toFloat(),
            longPauseCount = prosody?.longPauseCount,
            hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY),
            dayOfWeek = cal.get(java.util.Calendar.DAY_OF_WEEK),
            // Captured at write time, so the entry keeps the body context it
            // was actually spoken in. Reading it later would attach today's
            // sleep to last week's entry.
            sleepHours = body?.sleepHours?.toFloat(),
            hrvMs = body?.morningHrvMs?.toFloat(),
            restingHrBpm = body?.restingHrBpm?.toFloat(),
            stepsToday = body?.stepsToday,
            language = language,
            // A suggestion only, in its own column. selfLabel stays null until
            // the user picks one; nothing at save time can choose for them.
            suggestedMood = derived.suggestion,
            opensOn = opensOn,
        )
        db.entries().upsert(entry)
        // Returned so the Speak screen can reflect on exactly what was saved.
        entry
    }

    /**
     * Twin resolution: how much of you the Twin can actually see. Deliberately
     * NOT a random number for the mock -- it is entry count against a 200-entry
     * horizon, tempered by how many distinct people and places recur, because a
     * Twin that has read 200 entries about one topic knows less than one that has
     * read 60 across a life. Shown as a percentage in the design's badge.
     */
    suspend fun resolution(): Int = withContext(Dispatchers.IO) {
        val all = db.entries().allOnce()
        if (all.isEmpty()) return@withContext 0
        val volume = (all.size / 200f).coerceAtMost(1f)
        val breadth = (all.flatMap { com.dailyvox.app.system.ReadingLanguage.people(it) }.toSet().size / 40f).coerceAtMost(1f)
        ((0.6f * volume + 0.4f * breadth) * 100).toInt().coerceIn(0, 100)
    }

    /**
     * Load the lexicon, and -- only when explicitly asked for screenshots --
     * seed the demo journal.
     *
     * This method used to seed unconditionally. Every new install therefore
     * opened on 38 fabricated entries about Sarah, James, Emma and Priya, and
     * the release APK shipped that way. The seeder was written for store
     * screenshots and nothing ever gated it, which is a plausible mistake and a
     * severe one: a journal that invents its own contents has broken the only
     * promise it makes, and a user has no way to tell which entries are theirs.
     *
     * Two locks, because one was clearly not enough. `BuildConfig.DEBUG` means
     * R8 removes the whole branch from any release build; SEED_DEMO_DATA means
     * even a debug build needs `-PseedDemo` to ask for it. `-PseedDemoLang=de`
     * (es, fr, it, pt-BR) seeds the same journal in that language, for the
     * localized store screenshots.
     */
    suspend fun seedIfEmpty(context: Context) {
        Lexicon.ensureLoaded(context)
        purgeDemoData(context)
        clearUnreadValence(context)
        if (!BuildConfig.DEBUG || !BuildConfig.SEED_DEMO_DATA) return
        if (db.entries().count() > 0) return
        val (entries, checkIns) = DummyData.moodsAndCapsules(
            DummyData.entries(BuildConfig.SEED_DEMO_LANG), java.time.ZoneId.systemDefault())
        entries.forEach { db.entries().upsert(it) }
        checkIns.forEach { db.checkIns().upsert(it) }
    }

    /**
     * Take the demo journal back off phones that already received it.
     *
     * Gating the seeder fixes the next install and does nothing for the ones
     * already out there, where the fake entries are sitting in the database and
     * counting towards the streak, the constellation and the Twin's resolution.
     *
     * Runs once and records that it ran, so a debug build that deliberately
     * seeds with -PseedDemo does not have the data deleted out from under it on
     * the next launch. Skipped entirely when demo data is what was asked for.
     */
    private suspend fun purgeDemoData(context: Context) = withContext(Dispatchers.IO) {
        if (BuildConfig.DEBUG && BuildConfig.SEED_DEMO_DATA) return@withContext
        val prefs = context.getSharedPreferences("dailyvox", Context.MODE_PRIVATE)
        if (prefs.getBoolean(PURGED, false)) return@withContext
        val removed = db.entries().deleteByTexts(DummyData.demoTexts())
        prefs.edit().putBoolean(PURGED, true).apply()
        if (removed > 0) {
            android.util.Log.i("DailyVox", "Removed $removed seeded demo entries")
        }
    }

    /**
     * Once, after MIGRATION_4_5: entries whose stored valence the lexicon
     * cannot actually read (another language, or no scored word) become NULL,
     * whether 1.2 saved them as 0 or as a false-friend score, so they stop
     * being averaged in as moods. Non-English mood suggestions go with them. Recorded only after it ran with a
     * loaded lexicon -- with an empty table every row would look unread.
     */
    private suspend fun clearUnreadValence(context: Context) = withContext(Dispatchers.IO) {
        val table = Lexicon.table
        if (table.isEmpty()) return@withContext
        val prefs = context.getSharedPreferences("dailyvox", Context.MODE_PRIVATE)
        if (prefs.getBoolean(VALENCE_CLEARED, false)) return@withContext
        unreadValence(db.entries().allOnce(), table).forEach { db.entries().upsert(it) }
        prefs.edit().putBoolean(VALENCE_CLEARED, true).apply()
    }

    /** Typed or imported text: the platform classifier, on this phone, or null. */
    private fun detectLanguage(text: String): String? =
        com.dailyvox.app.system.TextLanguage.detect(appContext, text)

    companion object {

        private const val PURGED = "demo_data_purged"

        /**
         * The same scoring the journal search uses, with the score kept rather
         * than thrown away. Ask needs it to show each citation's match strength,
         * and a second implementation of the scoring would drift from this one
         * the first time either is touched.
         */
        /**
         * Journal search ranking. No abstention threshold on purpose: searching
         * is browsing, and a weak match is still worth showing when the user is
         * the one deciding whether it is what they meant. Ask goes through
         * [com.dailyvox.twin.Retrieval.retrieve] instead, which does abstain,
         * because there the Twin is the one deciding.
         *
         * The scoring itself lives in the engine so the two surfaces cannot
         * drift into ranking the same journal differently.
         *
         * B-9: the engine's tokenizer is Unicode-aware (letters plus combining
         * marks, NFC, locale-aware lower-casing), so "mamá" stays "mamá" and a
         * Devanagari query matches Devanagari entries. Each entry is tokenised
         * in its own stored language ([toSearchEntry]); the query in English
         * rules, which only decide the stopwords.
         */
        fun rank(q: String, all: List<Entry>): List<Pair<Entry, Float>> {
            val byId = all.associateBy { it.id }
            return com.dailyvox.twin.Retrieval.rank(q, all.map { it.toSearchEntry() })
                .mapNotNull { hit -> byId[hit.entryId]?.let { it to hit.score } }
        }

        fun rankWords(t: String): Set<String> = com.dailyvox.twin.Retrieval.words(t)

        /**
         * What the Journal shows for a typed query (a blank box never gets here;
         * the view model shows the whole journal for that).
         *
         * A query with no content words used to return EVERY entry: the old
         * [a-z0-9'] tokenizer cut a Devanagari query to nothing. The engine's
         * tokenizer now reads the script (B-9), and a query that still has no
         * content words ("the", "à") is no results, never the whole journal.
         */
        internal fun searchResults(q: String, all: List<Entry>): List<Entry> {
            if (rankWords(q).isEmpty()) return emptyList()
            return rank(q, all).map { it.first }
        }


        /**
         * Adds the prosody and ambient columns. All nullable, so existing rows
         * take NULL and simply report "no prosody" — which is exactly what an
         * entry recorded before the feature existed should say.
         */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                listOf(
                    "speakingRate REAL", "pitchMean REAL", "pitchVariability REAL",
                    "energyMean REAL", "pauseRatio REAL", "longPauseCount INTEGER",
                    "hourOfDay INTEGER", "dayOfWeek INTEGER",
                ).forEach { addColumnIfMissing(db, it) }
            }
        }

        /**
         * The app's suggested mood. Nullable and never backfilled: entries
         * written before this existed were not suggested anything, and saying
         * so is more honest than scoring them now.
         */
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                addColumnIfMissing(db, "suggestedMood TEXT")
            }
        }

        /**
         * After a transcript edit the suggestion follows the corrected words,
         * but only while it is still a live suggestion. Once the user has
         * picked a label, the old suggestion is the record of what they were
         * shown; once they have cleared the mood, there is nothing to revive.
         */
        internal fun resuggest(before: Entry, fresh: String?): String? =
            if (before.selfLabel == null && before.suggestedMood != null) fresh
            else before.suggestedMood

        /** Picking keeps the suggestion beside the choice; clearing drops both. */
        internal fun withLabel(entry: Entry, label: String?): Entry = entry.copy(
            selfLabel = label,
            suggestedMood = if (label == null) null else entry.suggestedMood,
        )

        /**
         * Valence becomes nullable: NULL is "the lexicon read nothing here",
         * which used to be stored as 0 and drawn as a neutral day.
         *
         * SQLite cannot drop NOT NULL in place, so the table is rebuilt and
         * every row copied by column NAME -- an install that came up through
         * the ADD COLUMN migrations has its columns in a different order from
         * a fresh one. Values are copied unchanged; [clearUnreadValence] then
         * clears the values the lexicon never actually read, at launch, because
         * telling those apart needs the lexicon and a migration has no access
         * to it.
         */
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                val cols = "`id`, `text`, `createdAt`, `durationSec`, `valence`, `entities`, " +
                    "`sleepHours`, `audioPath`, `photoPath`, `selfLabel`, `suggestedMood`, " +
                    "`speakingRate`, `pitchMean`, `pitchVariability`, `energyMean`, `pauseRatio`, " +
                    "`longPauseCount`, `hourOfDay`, `dayOfWeek`, `hrvMs`, `restingHrBpm`, `stepsToday`"
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `entries_new` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `durationSec` INTEGER NOT NULL, `valence` REAL, " +
                        "`entities` TEXT NOT NULL, `sleepHours` REAL, `audioPath` TEXT, `photoPath` TEXT, " +
                        "`selfLabel` TEXT, `suggestedMood` TEXT, `speakingRate` REAL, `pitchMean` REAL, " +
                        "`pitchVariability` REAL, `energyMean` REAL, `pauseRatio` REAL, " +
                        "`longPauseCount` INTEGER, `hourOfDay` INTEGER, `dayOfWeek` INTEGER, `hrvMs` REAL, " +
                        "`restingHrBpm` REAL, `stepsToday` INTEGER, PRIMARY KEY(`id`))"
                )
                db.execSQL("INSERT INTO `entries_new` ($cols) SELECT $cols FROM `entries`")
                db.execSQL("DROP TABLE `entries`")
                db.execSQL("ALTER TABLE `entries_new` RENAME TO `entries`")
            }
        }

        /**
         * "v5b": the first pass ("valence_unread_cleared_v5") cleared only
         * stored zeros. A new key so the wider pass below also runs on a phone
         * that already ran that one.
         */
        private const val VALENCE_CLEARED = "valence_unread_cleared_v5b"

        /**
         * The rows to rewrite, already rewritten.
         *
         * Valence: any stored value whose fresh [com.dailyvox.app.system.Valence.of]
         * is null, not only zeros. 1.2 scored non-English entries through the
         * lexicon's false friends ("die", "sin", "war"), so a German entry can
         * be sitting at -0.91 and a French one at +0.88, each still colouring a
         * mood dot, the 14-day line, the Twin and Year One. English text with a
         * scored word re-reads as exactly the engine score, so it is never
         * selected; a real 0 (two words that cancel) re-reads as 0 and stays.
         *
         * Suggested mood: 1.2's MoodSuggestion also wrote "Reads like Joy" on
         * non-English entries. Cleared when the text does not read as English
         * and the user did not pick a label themselves; a self-label is theirs
         * and is never touched.
         */
        internal fun unreadValence(all: List<Entry>, table: Map<String, Float>): List<Entry> =
            all.mapNotNull { e ->
                val clearValence = e.valence != null &&
                    com.dailyvox.app.system.Valence.of(e.text, table, e.language) == null
                val clearSuggestion = e.selfLabel == null && e.suggestedMood != null &&
                    !com.dailyvox.app.system.ReadingLanguage.reads(com.dailyvox.twin.LanguageFeature.MOOD, e)
                if (!clearValence && !clearSuggestion) null
                else e.copy(
                    valence = if (clearValence) null else e.valence,
                    suggestedMood = if (clearSuggestion) null else e.suggestedMood,
                )
            }

        /** The app's rule for "typed": no audio and no duration, as the Journal labels it. */
        internal fun isTyped(audioPath: String?, durationSec: Int): Boolean =
            audioPath.isNullOrBlank() && durationSec == 0

        /**
         * B-2: where an entry's language comes from. Spoken, the recogniser's
         * tag (null if none was asked for -- the platform picked, and we do not
         * know what). Typed, the on-device classifier. Never the phone's
         * locale: that is the language of the menus, not of the entry.
         */
        internal fun entryLanguage(
            audioPath: String?,
            durationSec: Int,
            spokenLanguage: String?,
            classify: () -> String?,
        ): String? = if (isTyped(audioPath, durationSec)) classify() else spokenLanguage

        /**
         * The language column (B-2). Nullable and never backfilled, like
         * suggestedMood: entries from before 1.3 have no record of what the
         * recogniser was asked for, so they say "unknown" rather than guess.
         */
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                addColumnIfMissing(db, "language TEXT")
            }
        }

        /**
         * 1.5: the time-capsule column and the mood check-in table. The column
         * is nullable and never backfilled (no existing entry is sealed). The
         * table's SQL is exactly what Room generates for [MoodCheckIn]
         * (schemas/7.json), or Room refuses to open the database.
         */
        val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                addColumnIfMissing(db, "opensOn INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `mood_checkins` (`id` TEXT NOT NULL, `day` TEXT NOT NULL, " +
                        "`mood` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_mood_checkins_day` ON `mood_checkins` (`day`)")
            }
        }

        /** Body context. Nullable, so pre-Health-Connect entries stay honest
         *  about having none rather than reporting zero steps and no pulse. */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                listOf("hrvMs REAL", "restingHrBpm REAL", "stepsToday INTEGER")
                    .forEach { addColumnIfMissing(db, it) }
            }
        }

        /**
         * `ALTER TABLE ... ADD COLUMN`, skipped when the column is already there.
         *
         * Schemas 1.json and 2.json are byte-identical: a build shipped the
         * prosody columns while `version` was still 1. On such an install a bare
         * ADD COLUMN throws "duplicate column name", and with no destructive
         * fallback that is a crash on every launch, forever. Checking first makes
         * every migration safe to run against a table that is already ahead.
         */
        internal fun addColumnIfMissing(db: androidx.sqlite.db.SupportSQLiteDatabase, definition: String) {
            val name = definition.substringBefore(' ')
            val present = db.query("PRAGMA table_info(entries)").use { c ->
                val col = c.getColumnIndexOrThrow("name")
                generateSequence { if (c.moveToNext()) c.getString(col) else null }.any { it == name }
            }
            if (!present) db.execSQL("ALTER TABLE entries ADD COLUMN $definition")
        }

        /** Every migration, in order. The migration test opens through these. */
        val ALL_MIGRATIONS: Array<androidx.room.migration.Migration>
            get() = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)

        @Volatile private var INSTANCE: Repo? = null
        fun get(context: Context): Repo = INSTANCE ?: synchronized(this) {
            // Before any write can score a valence.
            Lexicon.ensureLoaded(context)
            INSTANCE ?: Repo(
                Room.databaseBuilder(context.applicationContext, DailyVoxDb::class.java, "dailyvox.db")
                    .addMigrations(*ALL_MIGRATIONS)
                    // NO fallbackToDestructiveMigration. On a journal app that
                    // reads as "if the schema confuses us, delete their diary".
                    // Every future schema change needs a real migration here;
                    // failing loudly in development is the correct pressure.
                    .build(),
                context.applicationContext,
            ).also { INSTANCE = it }
        }
    }
}
