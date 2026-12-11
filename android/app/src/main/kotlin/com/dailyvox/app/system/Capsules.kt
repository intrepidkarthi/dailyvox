package com.dailyvox.app.system

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dailyvox.app.R
import com.dailyvox.app.data.Entry
import java.time.ZoneId

/**
 * "A message from you" (1.5): the notification on the day a time capsule
 * opens.
 *
 * Built exactly like [Reminders] and for the same reasons: an inexact
 * AlarmManager alarm (setAndAllowWhileIdle), no SCHEDULE_EXACT_ALARM, no
 * RECEIVE_BOOT_COMPLETED, no WorkManager and the permissions it drags in. ONE
 * pending alarm at a time, for the next capsule to open, re-armed on every app
 * resume (so a reboot only delays it to the next launch), after every seal,
 * open-early, import and delete, and when the clock or the zone moves.
 *
 * The notification is a courtesy, never the mechanism. A capsule opens because
 * its date has passed ([Sealed.isSealed] reads the clock), so a lost alarm, a
 * reboot or notifications turned off still leave the entry open in the app on
 * or after the date, and on Today for its first week.
 *
 * The notification never quotes the entry: it can be read on a locked phone.
 */
object Capsules {

    private const val CHANNEL = "dailyvox.capsule"
    private const val REQUEST = 4343
    private const val ID = 45
    /** Local hour the day's notification is due: morning, not midnight. */
    const val NOTIFY_HOUR = 9
    /** Capsule ids already announced, so one is never announced twice. */
    private const val PREF_ANNOUNCED = "capsules_announced"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("dailyvox", Context.MODE_PRIVATE)

    /** When the notification for a capsule opening at [opensOn] is due. */
    fun dueAt(opensOn: Long, zone: ZoneId): Long =
        Sealed.openingDayOf(opensOn, zone).atTime(NOTIFY_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
            .coerceAtLeast(opensOn)

    /** The next moment an alarm is needed, or null when no capsule is waiting. */
    fun nextDue(all: List<Entry>, announced: Set<String>, nowMillis: Long, zone: ZoneId): Long? =
        all.asSequence()
            .filter { it.opensOn != null && it.id !in announced }
            .map { dueAt(it.opensOn!!, zone) }
            .filter { it > nowMillis }
            .minOrNull()

    /**
     * Capsules that have opened and not been announced yet, oldest recording
     * first. Only the last week's: a capsule restored from a backup long after
     * its date is simply open, not news.
     */
    fun dueNow(all: List<Entry>, announced: Set<String>, nowMillis: Long, zone: ZoneId): List<Entry> =
        all.filter {
            it.opensOn != null && it.id !in announced &&
                dueAt(it.opensOn, zone).let { due -> due <= nowMillis && due > nowMillis - STALE_AFTER_MS }
        }.sortedBy { it.createdAt }

    private const val STALE_AFTER_MS = 7L * 24 * 60 * 60 * 1000

    /** Re-arm from the live table, off the main thread. Safe to call often. */
    fun rearm(context: Context) {
        val app = context.applicationContext
        io.execute { runCatching { arm(app, com.dailyvox.app.data.Repo.get(app).allBlocking()) } }
    }

    /**
     * Opened early, or deleted: the capsule must not be announced later. Marked
     * as announced rather than forgotten, so the id cannot fire on a restore.
     */
    fun markAnnounced(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val p = prefs(context)
        val set = p.getStringSet(PREF_ANNOUNCED, emptySet()).orEmpty() + ids
        p.edit().putStringSet(PREF_ANNOUNCED, set).apply()
    }

    private fun announced(context: Context): Set<String> =
        prefs(context).getStringSet(PREF_ANNOUNCED, emptySet()).orEmpty()

    internal fun arm(context: Context, all: List<Entry>, nowMillis: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val next = nextDue(all, announced(context), nowMillis, ZoneId.systemDefault())
        if (next == null) { alarms.cancel(pending(context)); return }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(context))
    }

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST, Intent(context, CapsuleReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL, context.getString(R.string.capsule_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = context.getString(R.string.capsule_channel_description) }
            )
        }
    }

    class CapsuleReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pending = goAsync()
            io.execute {
                try {
                    val app = context.applicationContext
                    val now = System.currentTimeMillis()
                    val zone = ZoneId.systemDefault()
                    val all = runCatching { com.dailyvox.app.data.Repo.get(app).allBlocking() }
                        .getOrDefault(emptyList())
                    // The clock or the zone moved: re-arm only.
                    if (intent.action != Intent.ACTION_TIMEZONE_CHANGED && intent.action != Intent.ACTION_TIME_CHANGED) {
                        val due = dueNow(all, announced(app), now, zone)
                        if (due.isNotEmpty()) {
                            notify(app, due, zone)
                            // Announced even when notifications are off: the
                            // entry is open in the app either way, and a stale
                            // "message from you" days later would be noise.
                            markAnnounced(app, due.map { it.id })
                        }
                    }
                    arm(app, all, now + 60_000L)
                } finally {
                    pending.finish()
                }
            }
        }

        private fun notify(context: Context, due: List<Entry>, zone: ZoneId) {
            if (!Reminders.canPostNotifications(context)) return
            ensureChannel(context)
            val recorded = MoodYear.localDay(due.first().createdAt, zone)
            // MEDIUM, the same as the locked card and the Today card ("recorded
            // 11 Dec 2026"), so the notification and the app name the day alike.
            val date = java.time.format.DateTimeFormatter
                .ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
                .withLocale(context.resources.configuration.locales[0])
                .format(recorded)
            val open = PendingIntent.getActivity(
                context, 1,
                Intent(context, com.dailyvox.app.MainActivity::class.java)
                    .putExtra("open_journal", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val title = context.getString(R.string.capsule_notification_title, date)
            val text = context.resources.getQuantityString(R.plurals.capsule_notification_text, due.size, due.size)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_speak)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            @Suppress("MissingPermission")  // checked above
            runCatching { NotificationManagerCompat.from(context).notify(ID, n) }
        }
    }

    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
}
