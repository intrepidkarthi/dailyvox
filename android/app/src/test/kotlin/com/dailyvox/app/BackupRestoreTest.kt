package com.dailyvox.app

import androidx.test.core.app.ApplicationProvider
import com.dailyvox.app.data.Repo
import com.dailyvox.app.system.Backup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

/**
 * A restore through the real [Repo] and Room: an iPhone backup lands with its
 * ids, capsules and check-ins, importing it again adds nothing, and this
 * phone's own export of the result restores onto itself as a no-op.
 *
 * ONE test method on purpose: [Repo.get] is a process-wide singleton bound to
 * the first test's application, so a second method would talk to a stale one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupRestoreTest {

    private fun fixture(name: String) =
        javaClass.classLoader!!.getResourceAsStream("backup/$name")!!.bufferedReader().readText()

    @Test fun `iPhone and Android backups restore once, and a second import adds nothing`() = runBlocking {
        val repo = Repo.get(ApplicationProvider.getApplicationContext())

        // iOS 1.16's shape: ISO dates, UUIDs, opensOn, moodCheckIns.
        assertEquals(3, repo.importJson(fixture("ios-1.16.json")))
        val entries = repo.observeAll().first()
        assertEquals(3, entries.size)
        val walk = entries.first { it.id == "6F1C2B8E-2C1D-4E52-9F3A-0B6E3A1D7C11" }
        assertEquals("happy", walk.selfLabel)
        assertEquals("joy", walk.suggestedMood)
        assertEquals("en-IN", walk.language)
        assertTrue(entries.single { it.id == "A0D7E0D4-8B44-4C3B-9E43-2F6D1E5B9A22" }.opensOn != null)
        assertEquals(2, repo.checkInsOnce().size)

        // Idempotent.
        assertEquals(0, repo.importJson(fixture("ios-1.16.json")))
        assertEquals(3, repo.observeAll().first().size)
        assertEquals(2, repo.checkInsOnce().size)

        // The Android-shaped file iOS 1.16's own tests restore (no ids, epoch
        // ms, check-ins in iOS's mood words): restores here too, once.
        assertEquals(2, repo.importJson(fixture("android_backup_1_5_from_ios_tests.json")))
        assertEquals(0, repo.importJson(fixture("android_backup_1_5_from_ios_tests.json")))
        assertEquals(6, repo.checkInsOnce().size)

        // This phone's own export of everything restores onto itself as nothing new.
        val mine = Backup.render(repo.observeAll().first(), repo.checkInsOnce(), ZoneId.systemDefault())
        assertEquals(0, repo.importJson(mine))
        assertEquals(5, repo.observeAll().first().size)
        assertEquals(6, repo.checkInsOnce().size)
    }
}
