package com.dailyvox.app.system

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.dailyvox.app.R

/**
 * Settings › Privacy check (1.5): facts read from the phone at the moment the
 * screen opens, never strings written in advance. If a future build ever
 * gained a permission, this screen would show it, because it asks Android.
 */
object PrivacyCheck {

    /** One permission the installed app requested, and whether it is held. */
    data class Permission(val name: String, val granted: Boolean)

    const val INTERNET = "android.permission.INTERNET"

    /** Everything the installed package requested, from PackageManager. */
    fun permissions(context: Context): List<Permission> {
        val pm = context.packageManager
        val info: PackageInfo = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 33)
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            else @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }.getOrNull() ?: return emptyList()
        return fromPackage(info.requestedPermissions, info.requestedPermissionsFlags)
    }

    /** Pure half of [permissions]: Android's two parallel arrays, zipped. */
    fun fromPackage(names: Array<String>?, flags: IntArray?): List<Permission> =
        names.orEmpty().mapIndexed { i, name ->
            Permission(name, ((flags?.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0)
        }

    fun holdsInternet(perms: List<Permission>): Boolean = perms.any { it.name == INTERNET }

    /** android:allowBackup, as the installed app reports it. */
    fun allowsBackup(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0

    /** A plain name for a permission, or null to show the raw one only. */
    fun label(name: String, packageName: String): Int? = when (name) {
        "android.permission.RECORD_AUDIO" -> R.string.privacy_perm_microphone
        "android.permission.POST_NOTIFICATIONS" -> R.string.privacy_perm_notifications
        "android.permission.VIBRATE" -> R.string.privacy_perm_vibration
        "android.permission.USE_BIOMETRIC", "android.permission.USE_FINGERPRINT" -> R.string.privacy_perm_biometric
        INTERNET -> R.string.privacy_perm_internet
        "$packageName.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" -> R.string.privacy_perm_internal
        else -> null
    }
}
