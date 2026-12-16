package com.dailyvox.app

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.dailyvox.app.data.DailyVoxDb
import com.dailyvox.app.data.MoodCheckIn
import com.dailyvox.app.data.Repo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.4 -> 1.5: a real version-6 database, exactly as 1.4 (schemas/6.json)
 * creates it, opened by Room through the app's own migration list. Room
 * validates every table, column and index against the 1.5 entities on open,
 * so a migration whose SQL drifts from what Room generates fails here, not on
 * somebody's phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationSevenTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** schemas/6.json, verbatim. */
    private val v6Entries = "CREATE TABLE IF NOT EXISTS `entries` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, " +
        "`createdAt` INTEGER NOT NULL, `durationSec` INTEGER NOT NULL, `valence` REAL, `entities` TEXT NOT NULL, " +
        "`sleepHours` REAL, `audioPath` TEXT, `photoPath` TEXT, `selfLabel` TEXT, `suggestedMood` TEXT, " +
        "`speakingRate` REAL, `pitchMean` REAL, `pitchVariability` REAL, `energyMean` REAL, `pauseRatio` REAL, " +
        "`longPauseCount` INTEGER, `hourOfDay` INTEGER, `dayOfWeek` INTEGER, `hrvMs` REAL, `restingHrBpm` REAL, " +
        "`stepsToday` INTEGER, `language` TEXT, PRIMARY KEY(`id`))"
    private val v6Hash = "6a1c718c1aaba5a9f264c361706c538d"

    private fun createVersionSix(name: String) {
        ctx.deleteDatabase(name)
        val cfg = SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(v6Entries)
                    db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                    db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '$v6Hash')")
                    db.execSQL("INSERT INTO entries (id, text, createdAt, durationSec, valence, entities, selfLabel, language) " +
                        "VALUES ('a', 'Dinner with Priya', 1764500000000, 42, 0.4, 'Priya', 'joy', 'en-US')")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(cfg).writableDatabase.close()
    }

    private fun open(name: String): DailyVoxDb =
        Room.databaseBuilder(ctx, DailyVoxDb::class.java, name)
            .addMigrations(*Repo.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

    @Test fun `a 1_4 journal opens in 1_5 with every entry intact and nothing sealed`() = runBlocking {
        createVersionSix("v6-upgrade.db")
        val db = open("v6-upgrade.db")
        val e = db.entries().byId("a")!!
        assertEquals("Dinner with Priya", e.text)
        assertEquals(42, e.durationSec)
        assertEquals("joy", e.selfLabel)
        assertEquals("en-US", e.language)
        assertNull(e.opensOn)
        assertTrue(db.checkIns().allOnce().isEmpty())
        // The new column and table take writes.
        db.entries().upsert(e.copy(opensOn = 1_800_000_000_000L))
        assertEquals(1_800_000_000_000L, db.entries().byId("a")!!.opensOn)
        db.checkIns().upsert(MoodCheckIn("c1", "2026-11-30", "joy", 1L, 1L))
        assertEquals("joy", db.checkIns().byDay("2026-11-30")!!.mood)
        db.close()
    }

    @Test fun `the database itself allows one check-in per day`() = runBlocking {
        createVersionSix("v6-unique.db")
        val db = open("v6-unique.db")
        db.checkIns().upsert(MoodCheckIn("c1", "2026-11-30", "joy", 1L, 1L))
        // A second row for the same day under a new id REPLACES the first
        // (OnConflictStrategy.REPLACE on the unique day index).
        db.checkIns().upsert(MoodCheckIn("c2", "2026-11-30", "fear", 1L, 2L))
        val rows = db.checkIns().allOnce()
        assertEquals(1, rows.size)
        assertEquals("fear", rows.single().mood)
        db.close()
    }

    @Test fun `running the 1_5 migration twice is harmless`() {
        createVersionSix("v6-twice.db")
        val cfg = SupportSQLiteOpenHelper.Configuration.builder(ctx).name("v6-twice.db")
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(db: SupportSQLiteDatabase) {}
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }).build()
        val raw = FrameworkSQLiteOpenHelperFactory().create(cfg).writableDatabase
        Repo.MIGRATION_6_7.migrate(raw)
        Repo.MIGRATION_6_7.migrate(raw)
        raw.query("SELECT opensOn FROM entries WHERE id = 'a'").use { c ->
            assertTrue(c.moveToFirst()); assertTrue(c.isNull(0))
        }
        raw.close()
    }
}
