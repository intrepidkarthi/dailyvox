package com.dailyvox.app.ui.screens

import com.dailyvox.app.ui.theme.link
import com.dailyvox.app.ui.theme.themeHeader
import com.dailyvox.app.ui.components.SpeechErrorCard
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyvox.app.R
import com.dailyvox.app.audio.AudioRecorder
import com.dailyvox.app.system.DailyQuestion
import com.dailyvox.app.system.Reflection
import com.dailyvox.app.audio.SpeechCapture
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import com.dailyvox.app.ui.components.MonoLabel
import com.dailyvox.app.ui.components.MoodPicker
import com.dailyvox.app.ui.components.moodWord
import com.dailyvox.app.ui.components.PrivateKeyboard
import kotlinx.coroutines.delay

/**
 * The record button is the app's most-seen control and is fully authored --
 * nothing here is a Material component wearing brand colours.
 *
 * Three states, three brand colours: idle is ink (Light) / amber (Dark),
 * recording is coral, processing is gold. Material's `error` role is bound to
 * coral for exactly this reason -- on iOS that colour means RECORDING, not
 * failure, and ThemeManager.swift refuses `.red` in a comment.
 *
 * THE 42-SECOND RING IS A SHAPE, NOT A CUTOFF. It fills to 42s and then keeps
 * counting, quietly. Every surface in the product treats 42 seconds as a soft
 * target, and a progress ring that stops there would invert the meaning of the
 * whole motif.
 */
@Composable
fun SpeakScreen(
    streak: com.dailyvox.app.system.Streak.State,
    resolution: Int,
    /** Stars filed since 1 January — the right-hand chip in spec §2.2. */
    yearCount: Int = 0,
    todayEntry: com.dailyvox.app.data.Entry? = null,
    firstEver: Boolean = false,
    autoStart: Boolean = false,
    onAutoStarted: () -> Unit = {},
    onSaved: (String, Int, String?) -> Unit,
    /** What the app read back from the entry just saved; null hides the card. */
    reflection: com.dailyvox.app.system.Reflection.Card? = null,
    onDismissReflection: () -> Unit = {},
    /** A mood picked on the reflection card, or null when it was cleared. */
    onReflectionMood: (String?) -> Unit = {},
    /** 7, 21 or 42 when the one-time Story offer is up; null hides it. */
    shareOffer: Int? = null,
    onShareOffer: () -> Unit = {},
    onDismissShareOffer: () -> Unit = {},
    onRecordingChanged: (Boolean) -> Unit = {},
    /** True while the night-sky recording dial fills the screen (not while
     *  typing, which stays on the page), so the system bars can match it. */
    onDialShowing: (Boolean) -> Unit = {},
    onInsights: () -> Unit = {},
    onSettings: () -> Unit = {},
    /** The entry from about a week ago, quoted; null hides the card. */
    weekAgo: com.dailyvox.app.system.Resurface.Memory? = null,
    /** Same date, earlier months and years. Empty hides them. */
    onThisDay: List<com.dailyvox.app.system.Resurface.Memory> = emptyList(),
    /** Last week, counted. Only passed on recap day. */
    recap: com.dailyvox.app.system.Resurface.Recap? = null,
    onOpenEntry: (com.dailyvox.app.data.Entry) -> Unit = {},
    /** Today's question ([DailyQuestion]). The default is the original line. */
    question: DailyQuestion.Question = DailyQuestion.Question.Everyday(0),
    /** "Another question". Only ever changes the words above the button. */
    onAnotherQuestion: () -> Unit = {},
    /** Today's mood check-in (1.5), or null. */
    checkInMood: String? = null,
    onCheckIn: (String?) -> Unit = {},
    onYear: () -> Unit = {},
    /** Time capsules that have opened, for their week on Today (1.5). */
    opened: List<com.dailyvox.app.system.Resurface.Opened> = emptyList(),
    /** The opening moment of the entry just sealed; null hides the note. */
    justSealed: Long? = null,
    onDismissJustSealed: () -> Unit = {},
    /** Seal an entry already saved (the reflection card's "Seal it"). */
    onSeal: (String, Long) -> Unit = { _, _ -> },
    /** A typed entry saved sealed until the given moment. */
    onSavedSealed: (String, Long) -> Unit = { t, _ -> onSaved(t, 0, null) },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val goldText = com.dailyvox.app.ui.theme.LocalDvPalette.current.rewardText
    val capture = remember { SpeechCapture(context) }
    val recorder = remember { AudioRecorder(context) }
    // The Today card's play chip. Same AudioQueue the Journal's "Play today"
    // pill uses, so the two behave identically.
    val todayQueue = remember { com.dailyvox.app.audio.AudioQueue() }
    var playingToday by remember { mutableStateOf(false) }
    val haptics = remember { com.dailyvox.app.system.Haptics(context) }
    var audioPath by remember { mutableStateOf<String?>(null) }
    // A deaf entry's file while it is being transcribed: leaving the screen
    // then must still file it (see the PROCESSING branch on dispose).
    var pendingFile by remember { mutableStateOf<String?>(null) }
    // The recorder is the witness when the recogniser hears nothing (S24).
    LaunchedEffect(Unit) { capture.soundCheck = { recorder.peak() > HEARD_PEAK } }
    // Handles the two cases the inline version could not: a permanent denial,
    // where re-launching the request is a silent no-op and the only way out is
    // app settings, and a permission granted in Settings while the app was
    // backgrounded, which nothing here used to notice.
    val mic = com.dailyvox.app.system.rememberMicPermission()
    val granted = mic.granted

    // "I can't talk right now" -- the onboarding escape hatch, kept for good.
    // Most of a day is spent around coworkers, customers or family, where
    // speaking to a journal aloud is not an option; a user asked for typing to
    // stay rather than vanish after the first star. Saveable, so a rotation or
    // a trip to another app mid-sentence does not lose the draft.
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    // A seal chosen in the composer, applied when the typed entry is saved.
    var typedSeal by rememberSaveable { mutableStateOf<Long?>(null) }
    // Which "Seal it" dialog is open: COMPOSER, an entry id, or none.
    var sealFor by rememberSaveable { mutableStateOf<String?>(null) }

    // ── Text first (1.5) ───────────────────────────────────────────────────
    // Re-read on every resume: a permission granted in Settings, a pack
    // installed, the switch flipped, or midnight passing after a failed
    // session all put the mic back in front without a restart.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Bumped when a session's outcome is recorded or the probe answers.
    var voiceTick by remember { mutableIntStateOf(0) }
    val textFirst = remember(resumeTick, voiceTick, granted, mic.denied) {
        com.dailyvox.app.system.TextFirst.decide(
            micGranted = granted,
            micDenied = mic.denied,
            // 2.1: what this phone can do for voice, asked before the mic is
            // shown -- recogniser present, its service on, a pack for the
            // language spoken (VoiceSupport).
            voice = com.dailyvox.app.audio.RecogniserService.status(context),
            voiceFailed = com.dailyvox.app.system.TextFirst.voiceFailed(context),
            preferTyping = com.dailyvox.app.system.TextFirst.prefersTyping(context),
        )
    }
    // The pack question needs the recogniser's answer for the current
    // language; ask once per language setting, as recording itself would.
    LaunchedEffect(resumeTick) {
        if (capture.state.value == SpeechCapture.State.IDLE && SpeechCapture.needsProbe(context) &&
            android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            capture.refreshLanguages { _, _ -> voiceTick++ }
        }
    }
    // A pack download that finished (or was scheduled) brings the mic back
    // without a restart: ask the recogniser again, then re-decide.
    val packState by capture.pack.collectAsState()
    LaunchedEffect(packState) {
        if (packState is com.dailyvox.app.audio.PackDownload.Done ||
            packState is com.dailyvox.app.audio.PackDownload.Scheduled) {
            if (SpeechCapture.needsProbe(context) && capture.state.value == SpeechCapture.State.IDLE)
                capture.refreshLanguages { _, _ -> voiceTick++ }
            else voiceTick++
        }
    }
    fun voiceOutcome(producedWords: Boolean) {
        com.dailyvox.app.system.TextFirst.recordVoiceOutcome(context, producedWords, java.time.LocalDate.now())
        voiceTick++
    }
    // 2.0: every voice start is marked, so a session that ends on an error card
    // (the microphone not detected, the recogniser giving up) or never ends at
    // all (the app closed mid-recording) still counts as voice failing here.
    fun startVoice() {
        com.dailyvox.app.system.TextFirst.markSessionStarted(context)
        recorder.start(); capture.start()
    }

    val state by capture.state.collectAsState()
    val captureError by capture.error.collectAsState()
    // An error card during a session the person started is voice failing on
    // this phone (2.0). A discarded session raises no card (SpeechCapture).
    LaunchedEffect(captureError) {
        if (captureError != null && com.dailyvox.app.system.TextFirst.sessionOpen(context)) voiceOutcome(producedWords = false)
    }
    val partial by capture.partial.collectAsState()
    val level by capture.level.collectAsState()
    var elapsed by remember { mutableIntStateOf(0) }
    // The name most recently caught in the live partial, for the "filed to your
    // sky" chip. Recomputed from the partial rather than stored, so it always
    // reflects what is actually on screen.
    val caughtEntity = remember(partial) {
        if (partial.isBlank()) null
        // Read in the language being spoken (B-5): quiet for German, where
        // every noun is capitalised, and for a caseless script.
        else com.dailyvox.twin.NameDetector
            .detect(partial, corpus = listOf(partial),
                    language = com.dailyvox.app.system.ReadingLanguage.of(
                        SpeechCapture.lastSessionLanguage(context), partial))
            .lastOrNull()
    }

    LaunchedEffect(state, typing) {
        onRecordingChanged(
            state == SpeechCapture.State.RECORDING || state == SpeechCapture.State.PAUSED || typing
        )
    }

    LaunchedEffect(state) {
        when (state) {
            SpeechCapture.State.RECORDING -> {
                // `elapsed` is reset where recording STARTS, not here. Resuming
                // from a pause re-enters this branch, and zeroing it there would
                // have thrown away the seconds already spoken.
                com.dailyvox.app.system.RecordingLive.onFinishRequested = { capture.stop() }
                while (true) {
                    com.dailyvox.app.system.RecordingLive.show(context, elapsed)
                    delay(1000)
                    elapsed++
                }
            }
            SpeechCapture.State.PAUSED -> {
                // The chip stays, frozen. A recording that is paused has not
                // ended, and clearing the notification would say it had.
                com.dailyvox.app.system.RecordingLive.onFinishRequested = { capture.stop() }
                com.dailyvox.app.system.RecordingLive.show(context, elapsed)
            }
            else -> {
                com.dailyvox.app.system.RecordingLive.hide(context)
                com.dailyvox.app.system.RecordingLive.onFinishRequested = null
            }
        }
    }

    // Saving is driven by the capture's own terminal state rather than by the
    // tap handler, so a recognizer that ends on silence saves the same way a
    // deliberate stop does.
    // Read through rememberUpdatedState: this collector is launched once, and
    // a plain capture would judge every later save against the streak as it
    // stood when the screen first opened.
    val liveStreak by rememberUpdatedState(streak)
    LaunchedEffect(Unit) {
        capture.finished.collect { text ->
            val path = recorder.stop()?.absolutePath
            if (text.isNotBlank()) voiceOutcome(producedWords = true)
            if (text.isNotBlank()) {
                onSaved(text, elapsed.coerceAtLeast(1), path)
                if (streakMilestone(liveStreak)) haptics.streakMilestone()
                else haptics.entrySaved()
            }
        }
    }

    // The recogniser went deaf mid-entry and the recorder carried on (see
    // SpeechCapture.deaf): the dial's level comes from the recorder, and the
    // words come from the file once the user stops and the mic is free.
    LaunchedEffect(state) {
        while (state == SpeechCapture.State.RECORDING) {
            if (capture.deaf) capture.feedLevel(kotlin.math.sqrt(recorder.peak()))
            delay(100)
        }
    }
    LaunchedEffect(Unit) {
        capture.needsFileTranscript.collect { before ->
            val seconds = elapsed.coerceAtLeast(1)
            val file = recorder.stop()
            if (file == null) {
                capture.fileDone()
                if (before.isNotBlank()) onSaved(before, seconds, null)
                return@collect
            }
            pendingFile = file.absolutePath
            val tag = SpeechCapture.fileTag(context, SpeechCapture.lastSessionLanguage(context))
            val heard = if (tag == null) "" else
                (com.dailyvox.app.audio.FileTranscriber.transcribe(context, file, tag)
                    as? com.dailyvox.app.audio.FileTranscriber.Result.Text)?.value.orEmpty()
            pendingFile = null
            capture.fileDone()
            // The deaf fallback's outcome, read, not changed: words from the
            // file mean voice works on this phone; none means it did not.
            voiceOutcome(producedWords = heard.isNotBlank())
            // No words is still an entry: the audio is kept and the entry page
            // offers to transcribe it again.
            onSaved(heard.ifBlank { before }, seconds, file.absolutePath)
            if (streakMilestone(liveStreak)) haptics.streakMilestone() else haptics.entrySaved()
        }
    }

    // Transcription failed, but the microphone worked and the audio is on disk.
    //
    // Save it anyway. Losing the recording is a strictly worse outcome than an
    // entry with no words in it: the words can be recovered later, from the
    // audio, by a better recogniser or by the user typing them. A deleted file
    // cannot be recovered by anything.
    //
    // This is the whole difference between "the app did not transcribe that"
    // and "the app threw away what you said", and until now it was the second.
    LaunchedEffect(Unit) {
        capture.unrecognised.collect {
            // Under two seconds with no words is a pocket tap or a cough, not an
            // entry: filing it would put an empty, unplayable-looking row in the
            // journal. The error card still says nothing was caught.
            if (elapsed < MIN_KEPT_SECONDS) {
                recorder.discard()
                com.dailyvox.app.system.TextFirst.closeSessionWithoutVerdict(context)
                return@collect
            }
            // Spoke for a while and the recogniser gave nothing back.
            voiceOutcome(producedWords = false)
            val path = recorder.stop()?.absolutePath ?: return@collect
            onSaved("", elapsed.coerceAtLeast(1), path)
            haptics.entrySaved()
        }
    }

    // Arrived from the widget or the Quick Settings tile. Fires once, and only
    // with the permission already granted -- launching a permission dialog from
    // a home-screen tap, with no context for why, is how apps get denied
    // permanently.
    LaunchedEffect(autoStart, granted) {
        if (autoStart && granted && state == SpeechCapture.State.IDLE) {
            onAutoStarted()
            haptics.recordStart()
            elapsed = 0
            startVoice()
        } else if (autoStart && !granted) {
            onAutoStarted()
        }
    }

    // Leaving the screen must take the notification with it, or a cancelled
    // recording leaves a "Listening" chip that nothing will ever clear.
    DisposableEffect(Unit) {
        onDispose {
            todayQueue.stop()
            // `capture.release()` only ends the recogniser. A recording still
            // open when the screen goes away would leave MediaRecorder holding
            // the microphone — and now that Pause exists, "still open" includes
            // a paused entry the user walked away from.
            //
            // PROCESSING is different: the user already pressed stop, so the
            // entry is theirs and only the transcript is late. Walking away
            // during "Filing it." used to delete the audio and the words with
            // it. File what exists -- the audio, plus whatever partial was
            // heard -- and let the entry say it has no transcript.
            when (capture.state.value) {
                SpeechCapture.State.IDLE -> Unit
                SpeechCapture.State.PROCESSING -> {
                    val path = recorder.stop()?.absolutePath ?: pendingFile
                    val heard = capture.partial.value
                    if (path != null || heard.isNotBlank()) onSaved(heard, elapsed.coerceAtLeast(1), path)
                }
                else -> recorder.discard()
            }
            capture.release()
            com.dailyvox.app.system.RecordingLive.hide(context)
            com.dailyvox.app.system.RecordingLive.onFinishRequested = null
        }
    }

    // Recording is a full-screen moment, not a state of this screen. The design
    // gives it its own navy dial (B2b), so hand off entirely rather than trying
    // to morph the idle layout around it.
    LaunchedEffect(state, typing) {
        onRecordingChanged(
            state == SpeechCapture.State.RECORDING || state == SpeechCapture.State.PAUSED || typing
        )
    }

    LaunchedEffect(state) {
        onDialShowing(state == SpeechCapture.State.RECORDING || state == SpeechCapture.State.PAUSED)
    }

    // Back closes the composer rather than leaving the app; the draft stays.
    androidx.activity.compose.BackHandler(enabled = typing) { typing = false }

    if (state == SpeechCapture.State.RECORDING || state == SpeechCapture.State.PAUSED) {
        RecordingDial(
            elapsed = elapsed,
            level = level,
            partial = partial,
            lastEntity = caughtEntity,
            paused = state == SpeechCapture.State.PAUSED,
            onStop = { haptics.recordStop(); capture.stop() },
            // Discard used to call `capture.stop()`, which emits `finished`,
            // which the collector below SAVES. The entry the user threw away
            // was filed anyway, audio and all.
            onDiscard = {
                haptics.recordStop()
                capture.cancel()
                recorder.discard()
                com.dailyvox.app.system.TextFirst.closeSessionWithoutVerdict(context)
                elapsed = 0
            },
            onPause = { capture.pause(); recorder.pause() },
            onResume = { capture.resume(); recorder.resume() },
            modifier = modifier,
        )
        return
    }

    // Scrollable, and not merely defensively: Play's pre-launch report tests at
    // 200% non-linear font scale, where a fixed column silently clips its last
    // child. The privacy card was already being pushed off-screen at default
    // scale once the nav icons grew the bar.
    // On a 426x952dp phone the fixed spacers left roughly a third of the screen
    // empty below the privacy card, which read as an unfinished screen rather
    // than a calm one. The column now grows into the space it is given: on tall
    // devices the weights distribute it, on short ones they collapse to zero and
    // the scroll takes over exactly as before.
    val tall = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 780

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The theme's header: a band and its weather for the seasons and the
        // banded festivals, a small motif for the rest. Drawn behind the header
        // only, never behind what the user wrote. Text on a band takes its ink.
        val pal = com.dailyvox.app.ui.theme.LocalDvPalette.current
        val onBand = pal.band?.takeIf { com.dailyvox.app.ui.theme.decorated(com.dailyvox.app.ui.theme.LocalThemeId.current, pal) }?.let { pal.onBand }
        val headInk = onBand ?: MaterialTheme.colorScheme.onBackground
        val headSoft = onBand?.copy(alpha = 0.82f) ?: MaterialTheme.colorScheme.onSurfaceVariant
        val headGold = onBand ?: goldText
        Column(Modifier.fillMaxWidth().themeHeader(bleed = 24.dp)) {
        Spacer(Modifier.height(14.dp))
        // Spec §2.2: greeting + date on the left, streak and star chips on the
        // right. This read "Day 21 · 17% resolved" — a progress figure that
        // belongs to the Twin tab, on the screen whose whole job is to make
        // tonight feel unhurried.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top) {
            Column {
                val cal = java.util.Calendar.getInstance()
                Text(
                    stringResource(when (cal.get(java.util.Calendar.HOUR_OF_DAY)) {
                        in 0..4 -> R.string.speak_greeting_night
                        in 5..11 -> R.string.speak_greeting_morning
                        in 12..16 -> R.string.speak_greeting_afternoon
                        else -> R.string.speak_greeting_evening
                    }),
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = headInk,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    com.dailyvox.app.system.LocaleFormat.dateFormat("EEEE, MMMM d", "EEEEMMMMd")
                        .format(java.util.Date()),
                    fontSize = 12.5.sp, color = headSoft,
                )
            }
            Row(verticalAlignment = Alignment.Top) {
                Column(horizontalAlignment = Alignment.End,
                       modifier = Modifier.clip(RoundedCornerShape(12.dp))
                           .clickable(onClick = onInsights)
                           .padding(horizontal = 8.dp, vertical = 6.dp)) {
                    // Someone coming back is welcomed, not shown the line a
                    // brand-new user sees. Insights carries what they kept.
                    Text(
                        when (streak.kind) {
                            com.dailyvox.app.system.Streak.Kind.ACTIVE -> androidx.compose.ui.res.pluralStringResource(
                                R.plurals.streak_header, streak.current, streak.current)
                            com.dailyvox.app.system.Streak.Kind.RETURNING ->
                                stringResource(R.string.streak_header_welcome_back)
                            com.dailyvox.app.system.Streak.Kind.NEW -> stringResource(R.string.streak_none_yet)
                        },
                        fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                        color = headInk,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        androidx.compose.ui.res.pluralStringResource(R.plurals.speak_year_count, yearCount, yearCount), fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, color = headGold,
                    )
                }
                Text(
                    "\u22EF",
                    fontSize = 20.sp,
                    color = headSoft,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onSettings)
                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .wrapContentSize(),
                )
            }
        }
        }
        if (com.dailyvox.app.ui.components.isGrille()) {
            Spacer(Modifier.height(12.dp))
            com.dailyvox.app.ui.components.GrilleDivider()
        }

        Spacer(Modifier.height(if (tall) 56.dp else 28.dp))
        // The question of the day. An invitation, never a gate: the record
        // button below works the same whatever it says, and most nights it is
        // not read at all. At rest, a tap on it (or on "Another question")
        // asks something else; while recording it gives way to the state.
        val asked = dailyQuestionText(question)
        val atRest = state == SpeechCapture.State.IDLE
        val anotherLabel = stringResource(R.string.daily_question_another_action)
        Text(
            when (state) {
                SpeechCapture.State.RECORDING -> stringResource(R.string.speak_state_listening)
                SpeechCapture.State.PROCESSING -> stringResource(R.string.speak_state_filing)
                // The signature question keeps the break it has always had.
                else -> if (question == DailyQuestion.Question.Everyday(0))
                    asked.replaceFirst(", ", ",\n") else asked
            },
            // A longer question steps down a size rather than filling the
            // screen; sp throughout, so the user's font scale still applies.
            fontSize = if (!atRest || asked.length <= 34) 32.sp else 26.sp,
            lineHeight = if (!atRest || asked.length <= 34) 38.sp else 32.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .then(
                    if (atRest && !typing) Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClickLabel = anotherLabel, onClick = onAnotherQuestion)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                    else Modifier
                ),
        )
        if (atRest && !typing) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.daily_question_another),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onAnotherQuestion)
                    .semantics { role = Role.Button }
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 12.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }

        // Text first: the composer leads when voice cannot work here, or when
        // the person asked for it. Only at rest; a recording in progress or
        // being filed keeps the record button's place.
        val textFirstActive = textFirst != null && state == SpeechCapture.State.IDLE
        if (typing || textFirstActive) {
            Spacer(Modifier.height(if (tall) 28.dp else 16.dp))
            TypedComposer(
                hint = asked,
                text = typed,
                onText = { typed = it },
                onSave = {
                    val t = typed.trim()
                    if (t.isNotEmpty()) {
                        // The same path a spoken entry takes, with no seconds and
                        // no audio: Journal and Entry detail already read that
                        // pair as "typed", and the Today card shows no play chip.
                        // Typed counts exactly like spoken, in text-first too.
                        val seal = typedSeal
                        onDismissReflection(); onDismissShareOffer(); onDismissJustSealed()
                        if (seal != null) onSavedSealed(t, seal) else onSaved(t, 0, null)
                        if (streakMilestone(streak)) haptics.streakMilestone()
                        else haptics.entrySaved()
                        typed = ""
                        typedSeal = null
                        typing = false
                    }
                },
                onBack = { typing = false },
                // In text-first the composer IS the screen: no "back to
                // speaking", and no keyboard thrown up on every visit.
                showBack = typing && !textFirstActive,
                autoFocus = typing,
                seal = typedSeal,
                onSeal = { sealFor = SEAL_COMPOSER },
                onClearSeal = { typedSeal = null },
            )
            if (textFirstActive && !typing) {
                Spacer(Modifier.height(16.dp))
                TextFirstMic(
                    reason = textFirst!!,
                    capture = capture,
                    onMic = {
                        if (!granted) mic.request()
                        else { onDismissReflection(); onDismissShareOffer(); capture.clearError(); haptics.recordStart(); elapsed = 0; startVoice() }
                    },
                    onFixMic = { mic.request() },
                )
            }
        } else {
            Spacer(Modifier.height(if (tall) 44.dp else 20.dp))
            // Scaled to the window. At a fixed 232dp the button plus the headline
            // filled a 640dp-tall phone on its own and pushed the airplane-mode card
            // below the fold -- that card is the product's entire argument, and
            // burying it on small devices is the one thing this screen cannot do.
            RecordButton(
                diameter = androidx.compose.ui.platform.LocalConfiguration.current
                    .screenHeightDp.dp.times(0.30f).coerceIn(168.dp, 232.dp),
                state = state,
                level = level,
                elapsed = elapsed,
                firstEver = firstEver,
                onTap = {
                    if (!granted) mic.request()
                    else if (state == SpeechCapture.State.RECORDING) { haptics.recordStop(); capture.stop() }
                    // Only from IDLE. A tap during PROCESSING used to reach here:
                    // capture.start() returned early, recorder.start() did not, and
                    // a second MediaRecorder opened over the entry being filed.
                    else if (state == SpeechCapture.State.IDLE) { onDismissReflection(); onDismissShareOffer(); capture.clearError(); haptics.recordStart(); elapsed = 0; startVoice() }
                },
            )

            Spacer(Modifier.height(22.dp))
            Text(
                if (state == SpeechCapture.State.RECORDING) "%d:%02d".format(elapsed / 60, elapsed % 60)
                else stringResource(if (!granted) R.string.speak_allow_mic else R.string.speak_tap_to_record),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (partial.isNotBlank()) partial else stringResource(R.string.speak_also_on_home),
                fontSize = 13.sp, lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 420.dp),
            )

            // Quiet, and only at rest. Same words as onboarding so the two read
            // as one feature. Offered with the microphone denied too: that user
            // has the strongest reason to want it. Not during PROCESSING, when
            // the entry being filed is still the screen's business.
            if (state == SpeechCapture.State.IDLE) {
                val typeInsteadDescription = stringResource(R.string.speak_cant_talk_description)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.speak_cant_talk),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = com.dailyvox.app.ui.theme.LocalDvPalette.current.link,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onDismissReflection(); onDismissShareOffer(); capture.clearError(); typing = true }
                        .semantics {
                            role = Role.Button
                            contentDescription = typeInsteadDescription
                        }
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 14.dp)
                        .wrapContentHeight(Alignment.CenterVertically),
                )
            }
        }

        // The failure, where the user is looking when it happens. Silently
        // returning to "Tap to start" taught people the button was broken.
        captureError?.let { err ->
            Spacer(Modifier.height(20.dp))
            SpeechErrorCard(err, capture, stringResource(R.string.speak_error_dismiss), onSecondary = { capture.clearError() })
        }

        // Something back for what was just given. Only at rest: while the next
        // entry is being filed, that entry is the screen's business.
        if (reflection != null && state == SpeechCapture.State.IDLE && !typing) {
            Spacer(Modifier.height(if (tall) 28.dp else 18.dp))
            ReflectionCard(reflection, onDismiss = onDismissReflection,
                           onMood = onReflectionMood, goldText = goldText,
                           onSeal = { sealFor = reflection.entryId })
        }

        // The one-time Story offer, after the save that made night 7, 21 or 42.
        // Below the reflection, so the entry is answered before anything asks.
        if (shareOffer != null && state == SpeechCapture.State.IDLE && !typing) {
            Spacer(Modifier.height(if (tall) 16.dp else 12.dp))
            ShareOfferCard(shareOffer, onShare = onShareOffer,
                           onNotNow = onDismissShareOffer, goldText = goldText)
        }

        sealFor?.let { target ->
            com.dailyvox.app.ui.components.SealDialog(
                onSeal = { at ->
                    if (target == SEAL_COMPOSER) typedSeal = at else onSeal(target, at)
                    sealFor = null
                },
                onDismiss = { sealFor = null },
            )
        }

        if (justSealed != null && state == SpeechCapture.State.IDLE && !typing) {
            Spacer(Modifier.height(if (tall) 16.dp else 12.dp))
            com.dailyvox.app.ui.components.JustSealedCard(justSealed, onDone = onDismissJustSealed)
        }

        // One tap, no recording, no typing (1.5). At rest only.
        if (state == SpeechCapture.State.IDLE && !typing) {
            Spacer(Modifier.height(if (tall) 24.dp else 16.dp))
            com.dailyvox.app.ui.components.MoodCheckInCard(checkInMood, onPick = onCheckIn, onYear = onYear)
        }

        // Today's entry, once it exists (B2). The design surfaces the star the
        // moment it has been made rather than waiting for the Journal tab.
        todayEntry?.let { e ->
            Spacer(Modifier.height(if (tall) 40.dp else 22.dp))
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 15.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    MonoLabel(stringResource(R.string.speak_today_label, com.dailyvox.app.system.LocaleFormat.dateFormat("h:mm a", "jmm").format(java.util.Date(e.createdAt))))
                    // It looked like a play button and was a label: no
                    // clickable, no player, nothing behind the triangle.
                    //
                    // The touch target sits on the Box, not on the chip. The
                    // chip is drawn at the design's size and would be a ~20dp
                    // target on its own — under the 48dp §8.6 asks for, and the
                    // one Play's pre-launch report measures.
                    //
                    // Only when there is audio: a typed entry showed "▶ 0:00",
                    // a play button with nothing behind it.
                    val playDescription = stringResource(
                        if (playingToday) R.string.speak_today_stop_description else R.string.speak_today_play_description)
                    if (!e.audioPath.isNullOrBlank()) Box(
                        Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable {
                                if (playingToday) {
                                    todayQueue.stop(); playingToday = false
                                } else {
                                    val path = e.audioPath
                                    if (path.isNullOrBlank()) {
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.speak_today_no_audio),
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        playingToday = true
                                        todayQueue.play(listOf(path)) { playingToday = false }
                                    }
                                }
                            }
                            .semantics {
                                contentDescription = playDescription
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "%s %d:%02d".format(
                                if (playingToday) "■" else "▶",
                                e.durationSec / 60, e.durationSec % 60,
                            ),
                            fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                // One flowing line, not two Texts side by side. The previous
                // version put the summary and the valence in a Row, so a long
                // summary pushed the score off the edge and a short one left it
                // stranded mid-line — neither aligned with anything.
                Text(
                    buildAnnotatedString {
                        append(e.text.take(44).trim())
                        if (e.text.length > 44) append("… ") else append(" ")
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        ) { e.valence?.let { append("%+.1f".format(it)) } }
                    },
                    fontSize = 12.sp, lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                )
            }
        }

        // The user's own past, quoted (the diary's payoff). At rest only, and
        // each card only when there is a real entry under it, so a new user
        // sees nothing here rather than an empty promise.
        if (state == SpeechCapture.State.IDLE && !typing) {
            // A capsule that opened: on Today for its first week (1.5).
            opened.forEach {
                Spacer(Modifier.height(if (tall) 28.dp else 18.dp))
                com.dailyvox.app.ui.components.CapsuleCard(it, goldText, onOpenEntry)
            }
            recap?.let {
                Spacer(Modifier.height(if (tall) 28.dp else 18.dp))
                com.dailyvox.app.ui.components.RecapCard(it, goldText, onOpenEntry)
            }
            weekAgo?.let {
                Spacer(Modifier.height(if (tall) 28.dp else 18.dp))
                com.dailyvox.app.ui.components.PastCard(it, goldText, onOpenEntry)
            }
            onThisDay.forEach {
                Spacer(Modifier.height(12.dp))
                com.dailyvox.app.ui.components.PastCard(it, goldText, onOpenEntry)
            }
        }

        Spacer(Modifier.height(if (tall) 48.dp else 24.dp))
        // The privacy claim, in the one place a user can act on it. Not a badge
        // for its own sake: it is the product's whole argument, stated where the
        // recording happens.
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // scheme.tertiary, not the v1.0 hex this was pinned to.
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.tertiary))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.speak_privacy_line),
                 fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                 modifier = Modifier.weight(1f))
            MonoLabel(stringResource(R.string.speak_privacy_calls))
        }
        Spacer(Modifier.height(if (tall) 132.dp else 112.dp))   // clears the floating nav pill
    }
}

/**
 * The payoff for an entry: a few calm lines read off what was just saved.
 *
 * Every line comes from [Reflection], which only reads the entry's own valence,
 * names, length and words, so nothing on this card is a guess. Lines with
 * nothing under them are not drawn at all, and the "for tomorrow" line is the
 * user's own sentence, quoted, or absent.
 *
 * TalkBack reads the card as one unit and announces it when it appears, since
 * a saved entry otherwise gives a screen-reader user nothing but a haptic.
 *
 * The mood row is the one part that is a guess, so it is marked as one in the
 * words, in the chip's outline and in what TalkBack says. It sits outside the
 * merged unit so each chip can be reached and tapped on its own.
 */
@Composable
private fun ReflectionCard(
    card: Reflection.Card,
    onDismiss: () -> Unit,
    onMood: (String?) -> Unit,
    goldText: Color,
    onSeal: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val res = LocalContext.current.resources
    val lines = buildList {
        if (card.wordless) add(res.getString(R.string.reflection_wordless))
        when (card.tone) {
            Reflection.Tone.LIGHT -> add(res.getString(R.string.reflection_tone_light))
            Reflection.Tone.EVEN -> add(res.getString(R.string.reflection_tone_even))
            Reflection.Tone.HEAVY -> add(res.getString(R.string.reflection_tone_heavy))
            null -> Unit
        }
        when (card.drift) {
            Reflection.Drift.LIGHTER -> add(res.getString(R.string.reflection_drift_lighter))
            Reflection.Drift.HEAVIER -> add(res.getString(R.string.reflection_drift_heavier))
            Reflection.Drift.SIMILAR -> add(res.getString(R.string.reflection_drift_similar))
            null -> Unit
        }
        card.person?.let { name ->
            add(
                if (card.personEarlier > 0) res.getQuantityString(
                    R.plurals.reflection_person_earlier, card.personEarlier, name, card.personEarlier)
                else res.getString(R.string.reflection_person, name)
            )
        }
    }
    val meta = buildList {
        if (!card.wordless) add(res.getQuantityString(R.plurals.reflection_words, card.words, card.words))
        if (card.typed) add(res.getString(R.string.reflection_typed))
        else add("%d:%02d".format(card.seconds / 60, card.seconds % 60))
    }.joinToString(" · ")
    val label = stringResource(R.string.reflection_label)
    val tomorrowLabel = stringResource(R.string.reflection_tomorrow_label)
    val tomorrowQuote = card.tomorrow?.let { stringResource(R.string.reflection_tomorrow_quote, it) }
    // Announced with the card as it first appeared, and frozen there: if the
    // live region's text changed on every chip tap, TalkBack would read the
    // whole card again each time. The chips announce their own state.
    val firstSuggestion = remember(card.entryId) { card.suggestedMood?.takeIf { card.moodIsSuggested } }
    val moodLine = firstSuggestion?.let {
        stringResource(R.string.reflection_mood_suggested_line, moodWord(it))
    }
    val spokenHeader = stringResource(R.string.reflection_spoken_header, label, meta)
    val spokenTomorrow = tomorrowQuote?.let { stringResource(R.string.reflection_spoken_tomorrow, tomorrowLabel, it) }
    val spoken = (listOf(spokenHeader) + lines +
        listOfNotNull(spokenTomorrow, moodLine)).joinToString(" ")
    val doneDescription = stringResource(R.string.reflection_done_description)
    // Shown once there was a mood to show, and kept after a clear so the user
    // can still pick one; a section that vanished on "Clear" would take the
    // picker with it.
    val showMood = remember(card.entryId) { card.mood != null }

    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                contentDescription = spoken
                liveRegion = LiveRegionMode.Polite
            },
        ) {
            Text(
                "✦ $label",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = goldText,
            )
            Spacer(Modifier.height(4.dp))
            MonoLabel(meta)
            lines.forEach { line ->
                Spacer(Modifier.height(10.dp))
                Text(line, fontSize = 15.sp, lineHeight = 21.sp, color = scheme.onSurface)
            }
            tomorrowQuote?.let { quote ->
                Spacer(Modifier.height(14.dp))
                Text(
                    tomorrowLabel,
                    fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    quote, fontSize = 15.sp, lineHeight = 21.sp,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.reflection_how_read),
                fontSize = 12.sp, lineHeight = 17.sp,
                color = scheme.onSurfaceVariant,
            )
        }
        if (showMood) {
            Spacer(Modifier.height(16.dp))
            ReflectionMood(card, onMood)
        }
        Spacer(Modifier.height(6.dp))
        // Same quiet text-button shape as "I can't talk right now", with the
        // touch target the size Play's pre-launch report measures.
        val sealDescription = stringResource(R.string.seal_action_description)
        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onSeal)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = sealDescription
                }
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The sealed letter, small: the same mark as the Journal card.
            com.dailyvox.app.ui.components.SealedLetter(
                com.dailyvox.app.ui.components.LetterState.Sealed, Modifier.width(21.dp), compact = true)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.seal_action), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                 color = com.dailyvox.app.ui.theme.LocalDvPalette.current.link)
        }
        Text(
            stringResource(R.string.reflection_done),
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = com.dailyvox.app.ui.theme.LocalDvPalette.current.link,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onDismiss)
                .semantics {
                    role = Role.Button
                    contentDescription = doneDescription
                }
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = 14.dp)
                .wrapContentHeight(Alignment.CenterVertically),
        )
        }
    }
}

/**
 * "Seven nights. Your sky is taking shape — share it?" Calm, flat, once.
 *
 * Share opens the Story preview (so the person sees exactly what would leave)
 * and the system share sheet goes from there. Not now closes it for good: the
 * offer was recorded as shown when it appeared, and nothing ever re-asks.
 */
@Composable
private fun ShareOfferCard(
    night: Int,
    onShare: () -> Unit,
    onNotNow: () -> Unit,
    goldText: Color,
) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(
        when (night) {
            7 -> R.string.share_offer_7
            21 -> R.string.share_offer_21
            else -> R.string.share_offer_42
        }
    )
    val note = stringResource(R.string.share_offer_note)
    val notNowDescription = stringResource(R.string.share_offer_not_now_description)
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        ) {
            Text(
                "✦ $title",
                fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(note, fontSize = 12.5.sp, lineHeight = 18.sp, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.align(Alignment.End),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.share_offer_not_now),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = com.dailyvox.app.ui.theme.LocalDvPalette.current.link,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onNotNow)
                    .semantics {
                        role = Role.Button
                        contentDescription = notNowDescription
                    }
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 14.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
            Text(
                stringResource(R.string.share_offer_share),
                fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = scheme.onPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.primary)
                    .clickable(onClick = onShare)
                    .semantics { role = Role.Button }
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 18.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
    }
}

/**
 * The mood on the reflection card: the app's suggestion, plainly called one,
 * or the user's own pick once they have made it. The picker is the entry
 * page's, so a mood chosen here is the same label in the same column.
 *
 * Tapping the outlined chip keeps the suggestion as the user's own; tapping
 * any other picks that instead; Clear leaves the entry with no mood at all.
 */
@Composable
private fun ReflectionMood(card: Reflection.Card, onMood: (String?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val mood = card.mood
    val (heading, body) = when {
        mood == null -> stringResource(R.string.reflection_mood_heading_mine) to
            stringResource(R.string.reflection_mood_none)
        card.moodIsSuggested -> stringResource(R.string.reflection_mood_heading_suggested) to
            stringResource(R.string.reflection_mood_suggested_body, moodWord(mood))
        else -> stringResource(R.string.reflection_mood_heading_mine) to
            stringResource(R.string.reflection_mood_chosen_body, moodWord(mood))
    }
    val clearDescription = stringResource(
        if (card.moodIsSuggested) R.string.reflection_mood_clear_suggested_description
        else R.string.reflection_mood_clear_description
    )

    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(heading, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                 color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(3.dp))
            Text(body, fontSize = 15.sp, lineHeight = 21.sp, color = scheme.onSurface)
        }
        Spacer(Modifier.height(10.dp))
        // No one-tap suggestion for a study participant: the tap would write the
        // app's guess into the research label (MoodSuggestion.offered).
        val studyLabelling = com.dailyvox.app.system.DailyQuestion.isPilot(LocalContext.current)
        MoodPicker(current = card.chosenMood,
                   suggested = card.suggestedMood.takeUnless { studyLabelling }, onPick = onMood)
        if (mood != null) {
            Text(
                stringResource(R.string.reflection_mood_clear),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = com.dailyvox.app.ui.theme.LocalDvPalette.current.link,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onMood(null) }
                    .semantics {
                        role = Role.Button
                        contentDescription = clearDescription
                    }
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 14.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
    }
}

/**
 * The typed composer. Onboarding's typed beat, lifted out for the Speak screen:
 * the same outlined field, the same mic-less keyboard, the same pair of
 * actions. It takes the record button's place rather than opening a sheet, so
 * the question above it is still the question being answered.
 */
@Composable
private fun TypedComposer(
    hint: String,
    text: String,
    onText: (String) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    showBack: Boolean = true,
    autoFocus: Boolean = true,
    /** The opening moment chosen with "Seal it", or null (1.5). */
    seal: Long? = null,
    onSeal: () -> Unit = {},
    onClearSeal: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) focus.requestFocus() }
    val canSave = text.isNotBlank()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            keyboardOptions = PrivateKeyboard,
            placeholder = { Text(hint) },
            minLines = 4,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp).focusRequester(focus),
        )
        Spacer(Modifier.height(8.dp))
        MonoLabel(stringResource(R.string.speak_typed_stored))
        Spacer(Modifier.height(10.dp))
        // "Seal it": default off. Once chosen, the date shows with a way back.
        val sealDescription = stringResource(R.string.seal_action_description)
        val clearLabel = stringResource(R.string.seal_clear)
        Row(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onSeal)
                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = sealDescription }
                .defaultMinSize(minHeight = 44.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The sealed letter, small: the same mark as the Journal card.
            com.dailyvox.app.ui.components.SealedLetter(
                com.dailyvox.app.ui.components.LetterState.Sealed, Modifier.width(21.dp), compact = true)
            Spacer(Modifier.width(6.dp))
            Text(
                if (seal != null) stringResource(R.string.sealed_until, com.dailyvox.app.ui.components.capsuleDate(seal))
                else stringResource(R.string.seal_action),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = if (seal != null) scheme.onSurface else com.dailyvox.app.ui.theme.LocalDvPalette.current.link,
            )
        }
        if (seal != null) {
            Text(
                clearLabel, fontSize = 13.sp, color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onClearSeal)
                    .semantics { role = Role.Button }
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 12.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.speak_typed_save),
            fontSize = 16.sp, fontWeight = FontWeight.Bold,
            color = if (canSave) scheme.onPrimary else scheme.onPrimary.copy(alpha = 0.6f),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (canSave) scheme.primary else scheme.primary.copy(alpha = 0.35f))
                .clickable(enabled = canSave, onClick = onSave)
                .semantics { role = Role.Button }
                .padding(vertical = 18.dp)
                .wrapContentWidth(Alignment.CenterHorizontally),
        )
        if (showBack) {
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.speak_typed_back),
            fontSize = 14.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onBack)
                .semantics { role = Role.Button }
                .padding(vertical = 12.dp)
                .wrapContentWidth(Alignment.CenterHorizontally),
        )
        }
    }
}

/**
 * The microphone in text-first mode: a secondary button, one line saying why
 * typing leads, and the fix when there is one. The reasons are
 * [com.dailyvox.app.system.TextFirst.Reason]; the person who simply prefers
 * typing gets the button and no explanation.
 */
@Composable
private fun TextFirstMic(
    reason: com.dailyvox.app.system.TextFirst.Reason,
    capture: SpeechCapture,
    onMic: () -> Unit,
    onFixMic: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val description = stringResource(R.string.textfirst_speak_instead_description)
    val pack by capture.pack.collectAsState()
    val linkInk = com.dailyvox.app.ui.theme.LocalDvPalette.current.link
    // Never a broken mic (2.1): where voice cannot work, the fix takes its
    // place. A scheduled pack download is the exception, because its own copy
    // says to record anyway and the audio waits for the pack.
    val showMic = com.dailyvox.app.system.TextFirst.offersMic(reason) ||
        (reason == com.dailyvox.app.system.TextFirst.Reason.PACK_MISSING && pack == com.dailyvox.app.audio.PackDownload.Scheduled)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 460.dp)) {
        if (showMic) Row(
            Modifier
                .clip(RoundedCornerShape(22.dp))
                .border(1.5.dp, linkInk, RoundedCornerShape(22.dp))
                .clickable(onClick = onMic)
                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = description }
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MicGlyph(linkInk, 16.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.textfirst_speak_instead), fontSize = 15.sp,
                 fontWeight = FontWeight.Bold, color = linkInk)
        }
        val service = remember(reason) { com.dailyvox.app.audio.RecogniserService.label(context) }
            ?: stringResource(R.string.speech_service_fallback_name)
        val line: String? = when (reason) {
            com.dailyvox.app.system.TextFirst.Reason.MIC_DENIED -> stringResource(R.string.textfirst_reason_mic)
            com.dailyvox.app.system.TextFirst.Reason.NO_RECOGNISER -> stringResource(R.string.textfirst_reason_recogniser)
            com.dailyvox.app.system.TextFirst.Reason.SERVICE_OFF -> stringResource(R.string.textfirst_reason_service_off, service)
            com.dailyvox.app.system.TextFirst.Reason.SERVICE_MISSING -> stringResource(R.string.textfirst_reason_service_missing)
            com.dailyvox.app.system.TextFirst.Reason.LANGUAGE_UNSUPPORTED -> stringResource(
                R.string.textfirst_reason_language,
                com.dailyvox.app.audio.LanguageTags.languageName(SpeechCapture.wanted(context).toLanguageTag()))
            com.dailyvox.app.system.TextFirst.Reason.PACK_MISSING -> stringResource(R.string.textfirst_reason_pack)
            com.dailyvox.app.system.TextFirst.Reason.VOICE_FAILED -> stringResource(R.string.textfirst_reason_failed)
            com.dailyvox.app.system.TextFirst.Reason.PREFERRED -> null
        }
        val fix: Int? = when (reason) {
            com.dailyvox.app.system.TextFirst.Reason.MIC_DENIED -> R.string.textfirst_fix_mic
            com.dailyvox.app.system.TextFirst.Reason.SERVICE_OFF -> R.string.textfirst_fix_service_off
            com.dailyvox.app.system.TextFirst.Reason.SERVICE_MISSING -> R.string.speech_get_service
            com.dailyvox.app.system.TextFirst.Reason.PACK_MISSING -> R.string.textfirst_fix_pack
            // No recogniser: nothing to open. The old "Open speech settings"
            // led to a screen that cannot add one.
            else -> null
        }
        line?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, fontSize = 13.sp, lineHeight = 19.sp,
                 color = scheme.onSurfaceVariant,
                 textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        fix?.let {
            val packText = if (reason == com.dailyvox.app.system.TextFirst.Reason.PACK_MISSING)
                com.dailyvox.app.ui.components.packLine(context.resources, pack) else null
            Text(
                packText ?: stringResource(it),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = if (packText != null) scheme.onSurfaceVariant else linkInk,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = packText == null) {
                        when (reason) {
                            com.dailyvox.app.system.TextFirst.Reason.MIC_DENIED -> onFixMic()
                            com.dailyvox.app.system.TextFirst.Reason.PACK_MISSING -> capture.downloadPack()
                            com.dailyvox.app.system.TextFirst.Reason.SERVICE_OFF ->
                                com.dailyvox.app.ui.components.openSpeechSettings(context,
                                    com.dailyvox.app.audio.VoiceSupport.routes(com.dailyvox.app.audio.VoiceStatus.SERVICE_OFF))
                            com.dailyvox.app.system.TextFirst.Reason.SERVICE_MISSING ->
                                com.dailyvox.app.ui.components.openSpeechSettings(context,
                                    com.dailyvox.app.audio.VoiceSupport.routes(com.dailyvox.app.audio.VoiceStatus.SERVICE_MISSING))
                            else -> com.dailyvox.app.ui.components.openSpeechSettings(context)
                        }
                    }
                    .semantics { role = Role.Button }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 14.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
            // The phone would not fetch it from here: the service's own
            // settings are where the pack can still be installed by hand.
            if (reason == com.dailyvox.app.system.TextFirst.Reason.PACK_MISSING &&
                pack == com.dailyvox.app.audio.PackDownload.Failed) {
                Text(
                    stringResource(R.string.speech_pack_open_settings),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = linkInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { com.dailyvox.app.ui.components.openSpeechSettings(context) }
                        .semantics { role = Role.Button }
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 14.dp)
                        .wrapContentHeight(Alignment.CenterVertically),
                )
            }
        }
    }
}

/** The record button's microphone, small, for secondary buttons. */
@Composable
private fun MicGlyph(ink: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = w * 0.1f
        drawRoundRect(
            color = ink, topLeft = Offset(w * 0.34f, 0f),
            size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.60f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.16f),
        )
        drawArc(
            color = ink, startAngle = 0f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(w * 0.20f, h * 0.22f),
            size = androidx.compose.ui.geometry.Size(w * 0.60f, h * 0.52f),
            style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
        drawLine(ink, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.92f), stroke,
                 cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** [sealFor]'s value for the composer's own seal (entry ids are UUIDs). */
private const val SEAL_COMPOSER = "composer"

@Composable
private fun RecordButton(
    diameter: androidx.compose.ui.unit.Dp,
    state: SpeechCapture.State,
    level: Float,
    elapsed: Int,
    firstEver: Boolean,
    onTap: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reward = com.dailyvox.app.ui.theme.LocalDvPalette.current.reward
    val recordDisc = com.dailyvox.app.ui.theme.LocalDvPalette.current.record
    // Grille: the ring is 42 slots, dim at rest and lit gold one a second while
    // recording; no orbiting star and no tint halo (gold is never decoration).
    val grille = com.dailyvox.app.ui.components.isGrille()
    val slotOff = com.dailyvox.app.ui.components.currentGrilleTokens().slotOff
    val label = stringResource(when (state) {
        SpeechCapture.State.RECORDING -> R.string.speak_button_stop
        SpeechCapture.State.PROCESSING -> R.string.speak_button_processing
        else -> R.string.speak_button_start
    })

    // FINAL-SPEC §2.2, read off the design's own markup rather than eyeballed:
    //   ring   r=70 in a 150 box, stroke 4.5, dasharray "0.1 10.37" -> 42 dots
    //   drift  120s / revolution
    //   star   9px gold, orbiting at 16s, inset -12
    //   mic    112dp disc, forest green, cream capsule glyph
    //
    // The dots are drawn individually rather than as a dashed stroke: Compose
    // has no stroke-linecap on a PathEffect dash, so a dashed circle renders as
    // 42 tiny rectangles instead of 42 round ticks.
    // §8.8: the solar-system idle is ambient, so it parks.
    val still = com.dailyvox.app.ui.components.reduceMotion()
    val spin = rememberInfiniteTransition(label = "ring")
    val driftRaw by spin.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(120_000, easing = LinearEasing), RepeatMode.Restart),
        label = "driftRaw",
    )
    val drift = if (still) 0f else driftRaw
    val orbitRaw by spin.animateFloat(
        0f, 360f,
        infiniteRepeatable(
            tween(if (state == SpeechCapture.State.RECORDING) 12_000 else 16_000,
                  easing = LinearEasing),
            RepeatMode.Restart,
        ),
        label = "orbitRaw",
    )
    val orbit = if (still) 0f else orbitRaw
    // Record start: mic scales 1 -> 1.08 on a spring (§4).
    // Finger down: 0.95, the same give iOS's button style has. Without it the
    // disc was a picture of a button until the tap landed.
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(
        when {
            pressed -> 0.95f
            state == SpeechCapture.State.RECORDING -> 1.08f
            else -> 1f
        },
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "press",
    )

    Box(contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(diameter)
                .semantics { contentDescription = label }
                .pointerInput(state) {
                    detectTapGestures(
                        onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                        onTap = { onTap() },
                    )
                }
        ) {
            val c = center
            val ringR = size.minDimension * 0.467f      // 70/150
            val litTicks = elapsed.coerceAtMost(42)

            // 42 ticks. Gold and lit for each elapsed second while recording;
            // faint and evenly spaced at rest.
            repeat(42) { i ->
                val a = Math.toRadians((drift + i * (360.0 / 42.0)) - 90.0)
                val p = Offset(
                    c.x + (ringR * kotlin.math.cos(a)).toFloat(),
                    c.y + (ringR * kotlin.math.sin(a)).toFloat(),
                )
                val on = state == SpeechCapture.State.RECORDING && i < litTicks
                if (grille) {
                    // A slot, pointing at the centre: 10 x 4 in the icon's units.
                    val u = Offset(p.x - c.x, p.y - c.y) / ringR
                    val half = 4.5.dp.toPx()
                    drawLine(
                        color = if (on) com.dailyvox.app.ui.theme.Grille.Gold else slotOff,
                        start = p - u * half, end = p + u * half,
                        strokeWidth = 3.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                    return@repeat
                }
                drawCircle(
                    color = if (on) reward else reward.copy(alpha = 0.28f),
                    radius = 2.25.dp.toPx(),
                    center = p,
                )
            }

            val discR = size.minDimension * 0.373f * press   // 112/300 of the box
            val base = if (state == SpeechCapture.State.RECORDING) recordDisc else scheme.primary
            if (grille) {
                drawCircle(base, radius = discR, center = c)
                return@Canvas
            }
            // The orbiting star — the "solar-system idle" the spec asks for.
            val oa = Math.toRadians(orbit - 90.0)
            val op = Offset(
                c.x + ((ringR + 6.dp.toPx()) * kotlin.math.cos(oa)).toFloat(),
                c.y + ((ringR + 6.dp.toPx()) * kotlin.math.sin(oa)).toFloat(),
            )
            drawCircle(reward.copy(alpha = 0.35f), radius = 7.dp.toPx(), center = op)
            drawCircle(reward, radius = 4.5.dp.toPx(), center = op)

            // The disc. Green acts in Day; at night the actor is gold, which is
            // already what colorScheme.primary resolves to.
            // Flat, like everything else in the product: no glow, no lit
            // crown. A flat tint ring stands in for the old blurred halo, and
            // the disc is one solid colour.
            drawCircle(base.copy(alpha = 0.16f), radius = discR * 1.08f, center = c)
            drawCircle(base, radius = discR, center = c)
        }

        // A microphone, drawn: capsule, the U-shaped holder, stem and foot.
        // The bare capsule read as a "0" or a pill; iOS shows mic.fill. Still
        // geometric strokes, per §8.9, and it rides the press scale.
        Canvas(Modifier.size(diameter * 0.25f * press)) {
            val w = size.width; val h = size.height
            // The glyph's ink is chosen against the disc it sits on, so it
            // clears 3:1 on the action disc and the recording disc alike
            // (ThemePaletteTest.micGlyphClearsThreeToOne).
            val ink = if (state == SpeechCapture.State.RECORDING) com.dailyvox.app.ui.theme.inkOn(recordDisc) else scheme.onPrimary
            val stroke = w * 0.085f
            drawRoundRect(
                color = ink,
                topLeft = Offset(w * 0.34f, 0f),
                size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.60f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.16f),
            )
            drawArc(
                color = ink, startAngle = 0f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(w * 0.20f, h * 0.22f),
                size = androidx.compose.ui.geometry.Size(w * 0.60f, h * 0.52f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
            drawLine(ink, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.90f), stroke,
                     cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(ink, Offset(w * 0.36f, h * 0.93f), Offset(w * 0.64f, h * 0.93f), stroke,
                     cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** Shortest wordless recording worth keeping as an audio-only entry. */
private const val MIN_KEPT_SECONDS = 2

/**
 * Loudest sample (0..1) above which the recorder counts as having heard the
 * room. About -24 dBFS: speech at arm's length clears it, a quiet room does
 * not. Shared with onboarding.
 */
internal const val HEARD_PEAK = 0.06f

/**
 * Every seventh day of a run, felt once: on the entry that makes it, not on a
 * second entry the same day. Read off [Streak.State.ifSpokenToday], so a grace
 * day is never counted towards the seven.
 */
private fun streakMilestone(s: com.dailyvox.app.system.Streak.State): Boolean =
    !s.spokenToday && s.ifSpokenToday % 7 == 0

/**
 * The words for a [DailyQuestion.Question]. Picking is pure and lives in
 * DailyQuestion; the words live in strings.xml so they translate. An index
 * past the end of a list (a translation that ships fewer questions) falls back
 * to the original line rather than crashing the home screen.
 */
@Composable
internal fun dailyQuestionText(
    q: DailyQuestion.Question,
    hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
): String {
    val everyday = androidx.compose.ui.res.stringArrayResource(R.array.daily_questions)
    val daytime = androidx.compose.ui.res.stringArrayResource(R.array.daily_questions_daytime)
    val plain = androidx.compose.ui.res.stringArrayResource(R.array.daily_questions_plain)
    val fallback = everyday.firstOrNull() ?: "How was your day, really?"
    return when (q) {
        is DailyQuestion.Question.Everyday ->
            QuestionTime.daytimeVariant(q.index, hour)?.let { daytime.getOrNull(it) }
                ?: everyday.getOrNull(q.index) ?: fallback
        is DailyQuestion.Question.Plain -> plain.getOrNull(q.index) ?: fallback
        is DailyQuestion.Question.Grounded -> stringResource(
            when {
                q.daysAgo <= 1 -> R.string.daily_question_grounded_yesterday
                q.daysAgo < 7 -> R.string.daily_question_grounded_days
                else -> R.string.daily_question_grounded_week
            },
            q.name,
        )
    }
}

/**
 * The greeting and the question must agree about the time of day. Two
 * everyday questions say "tonight"; under "Good morning" or "Good afternoon"
 * they read wrong, so in the greeting's daytime hours they are asked in a
 * daytime wording ([R.array.daily_questions_daytime]) instead. The hours are
 * the greeting's own (SpeakScreen header): 5-11 morning, 12-16 afternoon.
 */
internal object QuestionTime {
    /** Index in daily_questions -> index in daily_questions_daytime. */
    val EVENING_WORDED = mapOf(6 to 0, 15 to 1)

    fun isDaytime(hour: Int) = hour in 5..16

    fun daytimeVariant(everydayIndex: Int, hour: Int): Int? =
        if (isDaytime(hour)) EVENING_WORDED[everydayIndex] else null
}
