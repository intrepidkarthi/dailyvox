package com.dailyvox.app

import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import android.content.Context
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyvox.app.data.Entry
import com.dailyvox.app.ui.AppViewModel
import com.dailyvox.app.ui.nav.DailyVoxNavBar
import com.dailyvox.app.ui.nav.Destination
import com.dailyvox.app.ui.screens.*
import com.dailyvox.app.ui.theme.DailyVoxTheme

/** Overlay routes: full screens that are not nav destinations. */
private enum class Overlay { NONE, SETTINGS, INSIGHTS, YEAR, PRIVACY }

class MainActivity : FragmentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before setContent, and not optional on targetSdk 36:
        // windowOptOutEdgeToEdgeEnforcement is deprecated and disabled.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The window behind the first frame follows the theme the app is about
        // to draw. It was always cream, so the default (Sunset) theme opened
        // after dark on a cream flash before the navy sky arrived.
        val prefs = getSharedPreferences("dailyvox", MODE_PRIVATE)
        val night = nightFor(prefs.getString("theme", null))
        // Debug builds only: `--es dv_date 2026-12-24` sets the date the theme
        // season is judged by, so Christmas can be screenshotted in any month.
        if (com.dailyvox.app.BuildConfig.DEBUG) intent?.getStringExtra("dv_date")?.let {
            com.dailyvox.app.ui.theme.ThemeRelease.debugDate = runCatching { java.time.LocalDate.parse(it) }.getOrNull()
        }
        val themeId = com.dailyvox.app.ui.theme.ThemeRelease.applied(prefs.getString("themeId", null))
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(
            com.dailyvox.app.ui.theme.paletteFor(themeId, night).ground.toArgb()))
        // Text first (2.0): a recording the app never finished is a voice
        // failure, and an upgrader whose voice has worked keeps the mic first.
        com.dailyvox.app.system.TextFirst.recoverInterruptedSession(this, java.time.LocalDate.now())
        val app = applicationContext
        Thread {
            com.dailyvox.app.system.TextFirst.migrateVoiceWorked(app) {
                com.dailyvox.app.data.Repo.get(app).allBlocking().any { it.audioPath != null && it.text.isNotBlank() }
            }
        }.start()
        setContent { DailyVoxApp(vm, this) }
    }

    /**
     * Every return to the app counts as "opened" for the reminder's seven-evening
     * horizon, and re-arms the alarm a reboot may have cleared. Composition only
     * runs its bootstrap on a cold start, so a resume from the background would
     * otherwise leave a lapsed-looking stamp on someone using the app daily.
     * No dialog is raised here; the permission ask stays in the bootstrap.
     */
    override fun onResume() {
        super.onResume()
        com.dailyvox.app.system.Reminders.rescheduleIfEnabled(this)
        // Time capsules: re-armed here for the same reason (no boot receiver).
        com.dailyvox.app.system.Capsules.rearm(this)
    }

    /**
     * The splash is drawn by the system before any of this code runs, so it
     * cannot follow the Sunset theme on its own: after dark it flashed cream and
     * then cut to navy. The platform remembers a splash theme for the NEXT
     * launch, so leave it set to whatever the app looks like right now.
     */
    /** Night or day for a stored mode, before Compose is up. Nothing stored is
     *  [ThemeChoice.SYSTEM], the default since Grille. */
    private fun nightFor(stored: String?): Boolean = when (stored ?: "SYSTEM") {
        "DARK" -> true
        "SUNSET" -> com.dailyvox.app.system.SolarClock.isAfterSunset()
        "SYSTEM" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        else -> false
    }

    override fun onStop() {
        super.onStop()
        val night = nightFor(getSharedPreferences("dailyvox", MODE_PRIVATE).getString("theme", null))
        runCatching {
            splashScreen.setSplashScreenTheme(if (night) R.style.Theme_DailyVox_Night else R.style.Theme_DailyVox)
        }
    }
}

@Composable
private fun DailyVoxApp(vm: AppViewModel, activity: FragmentActivity) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("dailyvox", Context.MODE_PRIVATE) }

    var onboarded by rememberSaveable { mutableStateOf(prefs.getBoolean("onboarded", false)) }
    val lockAvailableNow = remember { com.dailyvox.app.security.AppLock.available(activity) }
    // Lock defaults ON, but ONLY where the device can honour it. Defaulting true
    // on a phone with no screen lock would gate the app behind a prompt that can
    // never succeed — a self-inflicted lockout on first run.
    var lockEnabled by rememberSaveable {
        mutableStateOf(prefs.getBoolean("lock", lockAvailableNow))
    }
    var unlocked by rememberSaveable { mutableStateOf(false) }
    // Re-lock after the app has been away, as iOS does on backgrounding
    // (AppLockManager.lock). Unlocking once used to keep the journal open until
    // Android happened to kill the process -- days, on a phone with free RAM.
    //
    // A grace period, not ON_STOP alone: on Android the file picker, the share
    // sheet and the permission dialogs all stop this activity, and locking
    // there would drop the user onto the lock screen mid-backup.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var stoppedAt = 0L
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> stoppedAt = android.os.SystemClock.elapsedRealtime()
                androidx.lifecycle.Lifecycle.Event.ON_START ->
                    if (stoppedAt != 0L && android.os.SystemClock.elapsedRealtime() - stoppedAt > RELOCK_AFTER_MS) {
                        unlocked = false
                    }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val lockAvailable = lockAvailableNow
    // DARK by default, not SYSTEM. The design package's recommended direction
    // (1c, "the middle path, and my recommendation") says it plainly: "dark by
    // default because the app is used at night". Defaulting to SYSTEM meant most
    // phones opened this on cream, which is the Light theme — technically in the
    // spec, and the reason the app read as beige and lifeless.
    // SYSTEM by default since Grille (Dec 2026): the brand is one system in two
    // modes and follows the phone. Only a mode someone actually chose is
    // stored, so every install that never touched it moves with the default;
    // an explicit Day, Night or Sunset is kept.
    var theme by rememberSaveable {
        mutableStateOf(runCatching { ThemeChoice.valueOf(prefs.getString("theme", null) ?: "SYSTEM") }
            .getOrDefault(ThemeChoice.SYSTEM))
    }
    // The palette is a separate choice from the Day/Night/Sunset mode, stored
    // under its own key, so every install from before themes reads as Default.
    var themeId by rememberSaveable {
        // Through the release list: a key for a theme this build does not ship
        // (written by a test build, or a later version restored) is Default.
        mutableStateOf(com.dailyvox.app.ui.theme.ThemeRelease.applied(prefs.getString("themeId", null)))
    }
    /** Set by B4's "Ask about this"; consumed by the Ask screen on arrival. */
    var askSeed by rememberSaveable { mutableStateOf<String?>(null) }
    // Debug builds only: `--es dv_open settings|appearance|twin|insights|dial` lands straight on a
    // screen, so screenshots of every theme can be scripted. Release ignores it.
    val debugOpen = remember {
        if (com.dailyvox.app.BuildConfig.DEBUG) activity.intent?.getStringExtra("dv_open") else null
    }
    var current by rememberSaveable { mutableStateOf(if (debugOpen == "twin") Destination.TWIN else Destination.SPEAK) }
    var overlay by rememberSaveable {
        mutableStateOf(when (debugOpen) {
            "settings", "appearance" -> Overlay.SETTINGS
            "insights" -> Overlay.INSIGHTS
            "year" -> Overlay.YEAR
            "privacy" -> Overlay.PRIVACY
            else -> Overlay.NONE
        })
    }
    var openEntry by remember { mutableStateOf<Entry?>(null) }
    // Recording takes the whole screen (B2b) — the tab bar would offer an exit
    // that silently discards what is being said.
    var isRecording by remember { mutableStateOf(false) }
    /** The recording dial (night sky) is on screen: the bars follow it. */
    var dialShowing by remember { mutableStateOf(false) }
    // Reminder defaults ON. Retention is the measured binding constraint and the
    // iOS reminder shipped OFF, so this is the lever that was never pulled. It
    // stays a switch the user can find in two taps, and the permission ask below
    // is the real consent gate.
    var reminderOn by rememberSaveable {
        mutableStateOf(prefs.getBoolean(com.dailyvox.app.system.Reminders.PREF_ENABLED, true))
    }
    var reminderHour by rememberSaveable { mutableStateOf(prefs.getInt("reminderHour", 21)) }

    // Launched from the widget or the Quick Settings tile. Read once and cleared,
    // so a configuration change does not re-arm the recorder behind the user.
    // A launcher shortcut's <extra android:value="true"/> arrives as the STRING
    // "true", not a boolean, so getBooleanExtra alone reads false and the
    // shortcut silently opens the app without recording. The widget and the tile
    // put a real boolean here, so both shapes have to be accepted.
    fun flag(name: String): Boolean {
        val i = activity.intent ?: return false
        val set = i.getBooleanExtra(name, false) || i.getStringExtra(name) == "true"
        i.removeExtra(name)
        return set
    }

    var autoRecord by remember { mutableStateOf(flag("start_recording")) }
    val openJournalOnLaunch = remember { flag("open_journal") }
    /** "Ask my Twin…" via the assistant or the launcher shortcut (§5). */
    val openAskOnLaunch = remember { flag("open_ask") }

    LaunchedEffect(openJournalOnLaunch) {
        if (openJournalOnLaunch) current = Destination.JOURNAL
    }

    LaunchedEffect(openAskOnLaunch) {
        if (openAskOnLaunch) current = Destination.ASK
    }

    val askNotifications = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        // The switch already flipped. If the permission is refused, put it back
        // rather than leaving a toggle on that will never produce a notification.
        if (granted) com.dailyvox.app.system.Reminders.schedule(context, reminderHour)
        else { reminderOn = false; prefs.edit().putBoolean("reminder", false).apply() }
    }

    // A passphrase is asked for at the moment it is needed, not stored anywhere.
    var pendingBackup by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingRestore by remember { mutableStateOf<android.net.Uri?>(null) }

    val pickBackup = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importFrom(context, uri, onPassphraseNeeded = { pendingRestore = it })
    }

    // CreateDocument, so the user chooses the destination. Anything the app
    // picks itself lands in storage Android wipes on uninstall.
    val saveBackup = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) pendingBackup = uri }

    val saveJson = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.writeExport(context, uri, passphrase = null) }


    val entries by vm.entries.collectAsStateWithLifecycle()

    // Plain-text exports write straight through the resolver: no temp file, so
    // nothing readable is left in app storage after the share.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun writeText(uri: android.net.Uri, body: String) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray()) }
        }
    }
    val saveMd = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri -> if (uri != null) scope.launch { writeText(uri, com.dailyvox.app.system.Exporters.markdown(context.resources, vm.allEntries())) } }
    val saveCsv = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) scope.launch { writeText(uri, com.dailyvox.app.system.Exporters.csv(vm.allEntries())) } }
    // The study export: the user picks where it lands and the app never sends
    // it anywhere.
    val saveResearch = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.writeResearchExport(context, uri) }

    val query by vm.query.collectAsStateWithLifecycle()
    val resolution by vm.resolution.collectAsStateWithLifecycle()
    val reflection by vm.reflection.collectAsStateWithLifecycle()
    val shareOffer by vm.shareOffer.collectAsStateWithLifecycle()

    // The past, brought back. Read from the whole table, keyed on the local
    // date so the cards move on at midnight rather than at the next write.
    val all by vm.all.collectAsStateWithLifecycle()
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    // 1.5: what may be read. Sealed entries are left out of every surface
    // below that reads words, moods or audio (Sealed.kt has the list). A
    // capsule opens at a local midnight, so keying on the date re-reads it.
    val readable = remember(all, today) {
        com.dailyvox.app.system.Sealed.readable(all, System.currentTimeMillis())
    }
    val opened = remember(all, today) {
        com.dailyvox.app.system.Resurface.opened(all, System.currentTimeMillis(), zone)
    }
    val checkIns by vm.checkIns.collectAsStateWithLifecycle()
    val justSealed by vm.justSealed.collectAsStateWithLifecycle()
    val todayCheckIn = remember(checkIns, today) {
        checkIns.firstOrNull { com.dailyvox.app.system.MoodYear.dayOf(it) == today }?.mood
    }
    val firstDay = com.dailyvox.app.system.Resurface.firstDayOfWeek(
        // LocalConfiguration, not context.resources: it recomposes when the
        // app's language changes (lint LocalContextConfigurationRead).
        androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    val weekAgo = remember(readable, today) {
        com.dailyvox.app.system.Resurface.weekAgo(readable, System.currentTimeMillis(), zone)
    }
    val onThisDay = remember(readable, today) {
        com.dailyvox.app.system.Resurface.onThisDay(readable, System.currentTimeMillis(), zone)
    }
    // The streak, from the live table and the local date, so it is right after
    // an import or a delete and moves on at midnight without a write. Every
    // screen below reads this one value (Streak.kt).
    val streak = remember(all, today) {
        com.dailyvox.app.system.Streak.of(all.map { it.createdAt }, System.currentTimeMillis(), zone)
    }
    val recap = remember(readable, today, firstDay) {
        com.dailyvox.app.system.Resurface.recap(
            readable, com.dailyvox.app.system.Resurface.lastWeekStart(today, firstDay), zone)
    }

    // The question above the record button. A function of the date and the
    // live table, so it holds all day, survives a relaunch, and forgets a
    // name the moment its entry is deleted. The pilot switch lives in
    // Settings, so it is re-read whenever an overlay closes.
    val pilot = remember(overlay) { com.dailyvox.app.system.DailyQuestion.isPilot(context) }
    var questionTurn by remember(today) {
        mutableIntStateOf(com.dailyvox.app.system.DailyQuestion.turn(context, today))
    }
    val question = remember(readable, today, pilot, questionTurn) {
        com.dailyvox.app.system.DailyQuestion.forDay(
            readable, System.currentTimeMillis(), zone, pilot, questionTurn)
    }

    val dark = when (theme) {
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
        // Re-read on every recomposition rather than cached: the theme should
        // change when the evening arrives, not only on next launch.
        // Follows the real sun (§2.8), not a fixed clock window.
        ThemeChoice.SUNSET -> com.dailyvox.app.system.SolarClock.isAfterSunset()
        ThemeChoice.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    DailyVoxTheme(darkTheme = dark, themeId = themeId) {
        // Debug only: the recording dial mid-entry, for theme screenshots.
        if (debugOpen == "dial") {
            Box(Modifier.fillMaxSize().background(com.dailyvox.app.ui.theme.LocalDvPalette.current.night.ground)) {
                com.dailyvox.app.ui.screens.RecordingDial(
                    elapsed = 28, level = 0.55f,
                    partial = "Sarah called on the drive home and I finally said it out loud",
                    lastEntity = "Sarah", paused = false,
                    onStop = {}, onDiscard = {}, onPause = {}, onResume = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
            return@DailyVoxTheme
        }
        if (!onboarded) {
            OnboardingScreen(onDone = { text, secs, path, remind ->
                // The first star is persisted as a REAL entry, exactly as iOS
                // does — so "that star is yours" is true and the app opens onto
                // a sky that already holds something.
                // Audio with no words is still the user's first entry: the
                // recogniser failed, they did not. It stays, untranscribed.
                if (text.isNotBlank() || path != null) vm.add(text, secs, path, onboarding = true)
                // The claim beat asked, and already requested the notification
                // permission if the answer was yes -- so the bootstrap below has
                // nothing left to ask. A no (or a denied dialog) turns it off.
                reminderOn = remind
                prefs.edit().putBoolean("onboarded", true)
                    .putBoolean(com.dailyvox.app.system.Reminders.PREF_ENABLED, remind).apply()
                onboarded = true
            })
            return@DailyVoxTheme
        }

        // Bootstrap, once onboarding is done: persist the defaults and arm the
        // alarm. Alarms do not survive a reboot and RECEIVE_BOOT_COMPLETED is
        // deliberately not declared, so this also serves as the reschedule.
        // Gated on being UNLOCKED, not merely onboarded. Firing the notification
        // dialog while BiometricPrompt is up cancels the prompt, and the user
        // lands on a bare "DailyVox is locked" screen on their very first run —
        // recoverable, but a stumble in the worst possible place. One dialog at
        // a time: unlock, then ask.
        LaunchedEffect(onboarded, unlocked, lockEnabled, reminderOn, reminderHour) {
            if (!onboarded) return@LaunchedEffect
            if (lockEnabled && lockAvailable && !unlocked) return@LaunchedEffect
            prefs.edit()
                .putBoolean(com.dailyvox.app.system.Reminders.PREF_ENABLED, reminderOn)
                .putInt(com.dailyvox.app.system.Reminders.PREF_HOUR, reminderHour)
                .putBoolean("lock", lockEnabled)
                .apply()
            if (!reminderOn) {
                com.dailyvox.app.system.Reminders.cancel(context)
            } else if (com.dailyvox.app.system.Reminders.canPostNotifications(context)) {
                com.dailyvox.app.system.Reminders.schedule(context, reminderHour)
            } else {
                askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // The lock gates EVERYTHING, before any entry text is composed. Prompting
        // over a screen that already rendered the journal would be theatre.
        //
        // `lockAvailable` is re-checked here, not just at the toggle. Someone can
        // enable the lock, then remove their screen lock in Android settings, and
        // come back to an app that would otherwise be permanently unopenable —
        // with no account and no cloud copy, that is unrecoverable data loss.
        if (lockEnabled && lockAvailable && !unlocked) {
            LockScreen(onUnlock = {
                com.dailyvox.app.security.AppLock.prompt(activity, onSuccess = { unlocked = true })
            })
            LaunchedEffect(Unit) {
                com.dailyvox.app.security.AppLock.prompt(activity, onSuccess = { unlocked = true })
            }
            return@DailyVoxTheme
        }

        // Predictive back, declared per state rather than branched after the
        // fact. On targetSdk 36 onBackPressed() is not called and KEYCODE_BACK is
        // not dispatched, so each layer that owns back has to say so: detail
        // first, then overlays, then any tab returns to Speak, and only Speak
        // falls through and exits.
        //
        // Detail and overlays use PredictiveBackHandler so the gesture PREVIEWS:
        // the page shrinks toward 0.92 and rounds its corners as the thumb
        // travels, and springs back if the swipe is abandoned (spec §3/§4).
        // iOS's edge swipe has no equivalent; this is where Android gets to be
        // better rather than equal.
        var backPeek by remember { mutableFloatStateOf(0f) }
        androidx.activity.compose.PredictiveBackHandler(enabled = openEntry != null || overlay != Overlay.NONE) { progress ->
            try {
                progress.collect { backPeek = it.progress }
                if (openEntry != null) openEntry = null
            else overlay = if (overlay == Overlay.PRIVACY) Overlay.SETTINGS else Overlay.NONE
            } finally {
                backPeek = 0f
            }
        }
        BackHandler(enabled = openEntry == null && overlay == Overlay.NONE && current != Destination.SPEAK) {
            current = Destination.SPEAK
        }

        // Asked for at the moment it is needed, held only for this dialog, and
        // never written to prefs — a passphrase saved next to the file it
        // protects is decoration.
        pendingBackup?.let { uri ->
            PassphraseDialog(
                title = androidx.compose.ui.res.stringResource(R.string.backup_passphrase_title),
                body = androidx.compose.ui.res.stringResource(R.string.backup_passphrase_body),
                confirmLabel = androidx.compose.ui.res.stringResource(R.string.backup_passphrase_confirm),
                requireLength = 8,
                onConfirm = { pass -> vm.writeExport(context, uri, pass); pendingBackup = null },
                onDismiss = { pendingBackup = null },
            )
        }

        pendingRestore?.let { uri ->
            PassphraseDialog(
                title = androidx.compose.ui.res.stringResource(R.string.restore_passphrase_title),
                body = androidx.compose.ui.res.stringResource(R.string.restore_passphrase_body),
                confirmLabel = androidx.compose.ui.res.stringResource(R.string.restore_passphrase_confirm),
                requireLength = 1,
                onConfirm = { pass ->
                    vm.importFrom(context, uri, passphrase = pass)
                    pendingRestore = null
                },
                onDismiss = { pendingRestore = null },
            )
        }

        // Null when closed; otherwise the card the share sheet should open on.
        var shareCard by remember {
            mutableStateOf<com.dailyvox.app.system.Shareables.Card?>(null)
        }
        shareCard?.let { c ->
            ShareSheet(entries = readable, initial = c, onDismiss = { shareCard = null })
        }

        val chromeVisible = openEntry == null && overlay == Overlay.NONE && !isRecording

        // Twin used to force navy in every theme, so the Scaffold container and
        // the nav bar had to be special-cased to match it. Now that the sky
        // follows the theme like every other screen, the special case is gone
        // and only the real theme drives the system bars.
        val view = androidx.compose.ui.platform.LocalView.current
        val palette = com.dailyvox.app.ui.theme.LocalDvPalette.current
        // The Twin tab is navy under BOTH themes (§8.4), so the surface behind
        // the status bar is dark there even in daylight. Driving the icons off
        // the theme alone painted dark glyphs on the night sky.
        //
        // But only while the sky is what is ON screen. Insights, Settings and
        // an entry open over the Twin tab on the page ground, and keying off
        // the tab alone left white icons on a light page (Insights' invisible
        // status bar in 1.3). Judge the colour actually behind the bars, so
        // every theme's ground gets the icons it needs.
        // The recording dial is night sky too, on every theme and mode.
        val skyShowing = (current == com.dailyvox.app.ui.nav.Destination.TWIN || dialShowing) &&
            overlay == Overlay.NONE && openEntry == null
        val behindBars = if (skyShowing) palette.night.ground else palette.ground
        val nightSurface = behindBars.luminance() < 0.5f
        androidx.compose.runtime.SideEffect {
            val window = (view.context as android.app.Activity).window
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !nightSurface
                // The gesture handle too, or it stays dark on the navy sky.
                isAppearanceLightNavigationBars = !nightSurface
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            // Navy edge to edge on Twin. The container stayed cream, so the
            // status-bar strip and the gap round the floating nav were cream
            // bands framing the "always night" sky. iOS ignores the top safe
            // area there; this is the same thing.
            containerColor = if (current == com.dailyvox.app.ui.nav.Destination.TWIN && overlay == Overlay.NONE && openEntry == null)
                palette.night.ground
            else androidx.compose.material3.MaterialTheme.colorScheme.background,
            bottomBar = {
                if (chromeVisible) DailyVoxNavBar(
                    // Follows the SCREEN, not the theme — a cream bar under the
                    // navy sky is the seam that made always-night look broken.
                    night = nightSurface,
                    current = current,
                    onSelect = { current = it },
                )
            },
        ) { padding ->
            val inner = Modifier.padding(padding)
            val detail = openEntry
            val peek = Modifier.graphicsLayer {
                val p = backPeek
                scaleX = 1f - 0.08f * p; scaleY = 1f - 0.08f * p
                shape = androidx.compose.foundation.shape.RoundedCornerShape((28f * p).dp)
                clip = p > 0f
            }

            when {
                detail != null -> EntryDetailScreen(
                    entry = detail,
                    onBack = { openEntry = null },
                    onDelete = { vm.delete(detail.id); openEntry = null },
                    onSelfLabel = { label ->
                        vm.setSelfLabel(detail.id, label)
                        openEntry = com.dailyvox.app.data.Repo.withLabel(detail, label)
                    },
                    onPhoto = { path ->
                        vm.attachPhoto(detail.id, path)
                        openEntry = detail.copy(photoPath = path)
                    },
                    onEdit = { edited ->
                        vm.editText(detail.id, edited)
                        // The suggestion follows the corrected words, by the
                        // same rule the row is saved with.
                        openEntry = detail.copy(text = edited).let {
                            it.copy(suggestedMood = com.dailyvox.app.data.Repo.resuggest(
                                detail, com.dailyvox.app.system.MoodSuggestion.offered(
                                    edited, com.dailyvox.app.data.Lexicon.table,
                                    com.dailyvox.app.system.DailyQuestion.isPilot(context))))
                        }
                    },
                    onTranscribed = { text, language ->
                        // Transcribed later from the saved audio: the words AND
                        // the language the recogniser heard them in (B-2).
                        vm.editText(detail.id, text, language)
                        openEntry = detail.copy(text = text, language = language)
                    },
                    onAsk = { question ->
                        // Close the entry and land on Ask with the question
                        // already sent — B4's action is a destination, not a
                        // dialog on top of the entry it is about.
                        askSeed = question
                        openEntry = null
                        current = com.dailyvox.app.ui.nav.Destination.ASK
                    },
                    modifier = inner.then(peek),
                )

                overlay == Overlay.INSIGHTS ->
                    InsightsScreen(
                        entries = readable, streak = streak,
                        onShareMilestone = { shareCard = com.dailyvox.app.system.Shareables.Card.MILESTONE },
                        recap = recap,
                        onOpenEntry = { openEntry = it },
                        onBack = { overlay = Overlay.NONE },
                        modifier = inner.then(peek),
                    )

                overlay == Overlay.YEAR -> YearScreen(
                    entries = readable,
                    checkIns = checkIns,
                    onOpenEntry = { openEntry = it },
                    onBack = { overlay = Overlay.NONE },
                    modifier = inner.then(peek),
                )

                overlay == Overlay.PRIVACY -> PrivacyCheckScreen(
                    entryCount = all.size,
                    onExport = { saveBackup.launch("dailyvox-backup.dvx") },
                    onBack = { overlay = Overlay.SETTINGS },
                    modifier = inner.then(peek),
                )

                overlay == Overlay.SETTINGS -> run {
                    SettingsScreen(
                        onBack = { overlay = Overlay.NONE },
                        entryCount = entries.size,
                        lockEnabled = lockEnabled,
                        lockAvailable = lockAvailable,
                        onLock = { on ->
                            lockEnabled = on
                            prefs.edit().putBoolean("lock", on).apply()
                            if (on) unlocked = true      // do not lock the user out mid-session
                        },
                        theme = theme,
                        onTheme = { theme = it; prefs.edit().putString("theme", it.name).apply() },
                        themeId = themeId,
                        onThemeId = { themeId = it; prefs.edit().putString("themeId", it.key).apply() },
                        startInAppearance = debugOpen == "appearance",
                        onShareReceipt = { shareCard = com.dailyvox.app.system.Shareables.Card.RECEIPT },
                        onExport = { saveJson.launch("dailyvox-journal.json") },
                        onExportMarkdown = { saveMd.launch("dailyvox-journal.md") },
                        onExportCsv = { saveCsv.launch("dailyvox-journal.csv") },
                        onExportEncrypted = { saveBackup.launch("dailyvox-backup.dvx") },
                        onExportPdf = { vm.exportPdf(context) },
                        onImport = { pickBackup.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onExportResearch = { saveResearch.launch("dailyvox-research.json") },
                        onPrivacyCheck = { overlay = Overlay.PRIVACY },
                        reminderOn = reminderOn,
                        reminderHour = reminderHour,
                        onReminder = { on, hour ->
                            reminderOn = on; reminderHour = hour
                            prefs.edit().putBoolean("reminder", on).putInt("reminderHour", hour).apply()
                            if (!on) com.dailyvox.app.system.Reminders.cancel(context)
                            else if (android.os.Build.VERSION.SDK_INT >= 33 &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context, android.Manifest.permission.POST_NOTIFICATIONS
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            else com.dailyvox.app.system.Reminders.schedule(context, hour)
                        },
                        modifier = inner.then(peek),
                    )
                }

                // 150 ms cross-fade between tabs (spec §4); a hard cut read as
                // the screen reloading.
                else -> androidx.compose.animation.Crossfade(
                    targetState = current,
                    animationSpec = androidx.compose.animation.core.tween(150),
                    label = "tab",
                ) { tab -> when (tab) {
                    Destination.SPEAK -> SpeakScreen(
                        streak = streak,
                        resolution = resolution,
                        yearCount = entries.count {
                            val c = java.util.Calendar.getInstance()
                            val thisYear = c.get(java.util.Calendar.YEAR)
                            c.timeInMillis = it.createdAt
                            c.get(java.util.Calendar.YEAR) == thisYear
                        },
                        firstEver = entries.isEmpty(),
                        todayEntry = readable.firstOrNull {
                            com.dailyvox.app.system.Streak.localDay(it.createdAt, zone) == today
                        },
                        autoStart = autoRecord,
                        onAutoStarted = { autoRecord = false },
                        onSaved = { text, secs, path -> vm.add(text, secs, path) },
                        reflection = reflection,
                        onDismissReflection = vm::dismissReflection,
                        shareOffer = shareOffer,
                        onShareOffer = {
                            vm.dismissShareOffer()
                            shareCard = com.dailyvox.app.system.Shareables.Card.STORY
                        },
                        onDismissShareOffer = vm::dismissShareOffer,
                        onReflectionMood = vm::setReflectionMood,
                        onRecordingChanged = { isRecording = it },
                        onDialShowing = { dialShowing = it },
                        onInsights = { overlay = Overlay.INSIGHTS },
                        onSettings = { overlay = Overlay.SETTINGS },
                        weekAgo = weekAgo,
                        onThisDay = onThisDay,
                        recap = recap?.takeIf {
                            com.dailyvox.app.system.Resurface.isRecapDay(today, firstDay)
                        },
                        onOpenEntry = { openEntry = it },
                        question = question,
                        onAnotherQuestion = {
                            questionTurn += 1
                            com.dailyvox.app.system.DailyQuestion.setTurn(context, today, questionTurn)
                        },
                        checkInMood = todayCheckIn,
                        onCheckIn = vm::checkIn,
                        onYear = { overlay = Overlay.YEAR },
                        opened = opened,
                        justSealed = justSealed,
                        onDismissJustSealed = vm::dismissJustSealed,
                        onSeal = { id, at -> vm.seal(id, at) },
                        onSavedSealed = { text, at -> vm.add(text, 0, null, opensOn = at) },
                        modifier = inner,
                    )
                    Destination.JOURNAL -> JournalScreen(
                        onAsk = { current = Destination.ASK },
                        entries = entries, query = query, onQuery = vm::setQuery,
                        onOpen = { openEntry = it },
                        onSpeak = { current = Destination.SPEAK },
                        onOpenEarly = { e ->
                            vm.openEarly(e.id)
                            openEntry = e.copy(opensOn = null)
                        },
                        modifier = inner,
                    )
                    Destination.TWIN -> TwinScreen(
                        onShare = { shareCard = com.dailyvox.app.system.Shareables.Card.MY_SKY },
                        entries = readable, resolution = resolution,
                        onAsk = { current = Destination.ASK },
                        onInsights = { overlay = Overlay.INSIGHTS },
                        modifier = inner,
                    )
                    Destination.ASK -> AskScreen(
                        // The whole readable journal, never the Journal's search
                        // results and never a sealed entry (1.5).
                        entries = readable,
                        onOpenEntry = { openEntry = it },
                        seedQuestion = askSeed,
                        onSeedConsumed = { askSeed = null },
                        modifier = inner,
                    )
                } }
            }
        }
    }
}

@Composable
private fun PassphraseDialog(
    title: String,
    body: String,
    confirmLabel: String,
    requireLength: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(title) },
        text = {
            Column {
                androidx.compose.material3.Text(body, fontSize = 13.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(14.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    label = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.passphrase_field)) },
                    visualTransformation = if (visible)
                        androidx.compose.ui.text.input.VisualTransformation.None
                    else
                        androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        // Typing a long passphrase blind, twice, is how people end
                        // up choosing a short one.
                        androidx.compose.material3.TextButton(onClick = { visible = !visible }) {
                            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(if (visible) R.string.passphrase_hide else R.string.passphrase_show))
                        }
                    },
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                enabled = value.length >= requireLength,
                onClick = { onConfirm(value) },
            ) { androidx.compose.material3.Text(confirmLabel) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.passphrase_cancel))
            }
        },
    )
}

/** Shown while locked. Deliberately says nothing about the journal's contents. */
@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            androidx.compose.material3.Text(
                androidx.compose.ui.res.stringResource(R.string.lock_title),
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Text(
                androidx.compose.ui.res.stringResource(R.string.lock_unlock),
                modifier = Modifier
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .background(androidx.compose.material3.MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onUnlock)
                    .padding(horizontal = 30.dp, vertical = 15.dp),
                color = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

/** How long the app may be out of sight before the lock re-engages. */
private const val RELOCK_AFTER_MS = 30_000L
