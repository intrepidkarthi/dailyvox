package com.dailyvox.app

import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.dailyvox.app.system.PrivacyCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Privacy check (1.5): the facts come from the installed package, not from copy. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyCheckTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun `Android's parallel arrays become permissions with their grant state`() {
        val perms = PrivacyCheck.fromPackage(
            arrayOf("android.permission.RECORD_AUDIO", "android.permission.VIBRATE"),
            intArrayOf(0, PackageInfo.REQUESTED_PERMISSION_GRANTED),
        )
        assertEquals(listOf(false, true), perms.map { it.granted })
        assertFalse(PrivacyCheck.holdsInternet(perms))
        assertTrue(PrivacyCheck.holdsInternet(perms + PrivacyCheck.Permission(PrivacyCheck.INTERNET, true)))
        assertTrue(PrivacyCheck.fromPackage(null, null).isEmpty())
    }

    @Test fun `the installed app requests no internet and only the promised permissions`() {
        val names = PrivacyCheck.permissions(ctx).map { it.name }
        assertFalse(PrivacyCheck.INTERNET in names)
        assertTrue("android.permission.RECORD_AUDIO" in names)
        // The manifest's public promise: mic, notifications, vibration,
        // biometrics, plus androidx's app-private receiver permission.
        val allowed = setOf(
            "android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS",
            "android.permission.VIBRATE", "android.permission.USE_BIOMETRIC",
            "${ctx.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
        assertTrue("unexpected: ${names - allowed}", (names - allowed).isEmpty())
        names.forEach { assertTrue("no plain name for $it", PrivacyCheck.label(it, ctx.packageName) != null) }
    }

    @Test fun `cloud backup is read from the installed app, and it is off`() {
        assertFalse(PrivacyCheck.allowsBackup(ctx))
    }

    @Test fun `an unknown permission is shown by its raw name`() {
        assertNull(PrivacyCheck.label("com.example.SOMETHING", ctx.packageName))
    }
}
