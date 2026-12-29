package com.dailyvox.app.system

import android.content.Context
import com.dailyvox.app.audio.VoiceStatus
import com.dailyvox.app.audio.pickRecognizerLanguage
import java.time.LocalDate
import java.util.Locale

/**
 * Speak, text first (1.5, made the default in 2.0): when voice cannot work on this phone, the typing
 * composer leads and the microphone becomes the secondary button, with one line
 * saying why and a link to fix it. When voice works again, the mic leads again.
 *
 * [decide] is the whole rule and is pure, so it is tested on the JVM. The
 * screen gathers the inputs on every resume ([com.dailyvox.app.ui.screens.SpeakScreen]).
 *
 * The voice-failed signal is READ from what the capture already reports
 * (nothing came back, or the deaf fallback's file transcript came back empty);
 * [com.dailyvox.app.audio.SpeechCapture] itself, and its Galaxy S24 deaf-mode
 * fallback, are not touched by any of this.
 *
 * 2.0, after the Play reviews (every one was voice failing on a Redmi or a
 * Galaxy): a new install opens on typing, a voice failure lasts until voice
 * next produces words instead of until midnight, and a session that never
 * reports back (an error card, or the app closing mid-recording) counts as a
 * failure. Someone whose voice has worked keeps the mic first.
 */
object TextFirst {

    /** Why Speak starts with typing. Null from [decide] means mic first. */
    enum class Reason {
        /** The microphone was refused, including "don't ask again". */
        MIC_DENIED,
        /** No on-device recogniser on this phone, and nothing to install fixes it. */
        NO_RECOGNISER,
        /** The maker's on-device speech service is installed and turned off (2.1). */
        SERVICE_OFF,
        /** The maker's on-device speech service is not installed (2.1). */
        SERVICE_MISSING,
        /** The recogniser listed its languages and the one spoken is not among them (2.1). */
        LANGUAGE_UNSUPPORTED,
        /** The offline pack for the speaking language is not installed. */
        PACK_MISSING,
        /** Voice failed and produced no words. Lasts until a voice session produces words (2.0; was until midnight). */
        VOICE_FAILED,
        /** Settings › Start with typing, which is on for a new install (2.0). */
        PREFERRED,
    }

    /**
     * The first reason that applies, in order of how much it blocks voice.
     *
     * [micDenied] is a refusal the user gave, not "never asked": a fresh
     * install still leads with the mic and asks for it at the first tap.
     *
     * 2.1: a phone that cannot do voice at all outranks a refused microphone.
     * Asking for the mic there was asking for a permission nothing would use.
     */
    fun decide(
        micGranted: Boolean,
        micDenied: Boolean,
        voice: VoiceStatus,
        voiceFailed: Boolean,
        preferTyping: Boolean,
    ): Reason? = when {
        voice == VoiceStatus.NO_RECOGNISER -> Reason.NO_RECOGNISER
        voice == VoiceStatus.SERVICE_OFF -> Reason.SERVICE_OFF
        voice == VoiceStatus.SERVICE_MISSING -> Reason.SERVICE_MISSING
        !micGranted && micDenied -> Reason.MIC_DENIED
        voice == VoiceStatus.LANGUAGE_UNSUPPORTED -> Reason.LANGUAGE_UNSUPPORTED
        voice == VoiceStatus.NEEDS_DOWNLOAD -> Reason.PACK_MISSING
        voiceFailed -> Reason.VOICE_FAILED
        preferTyping -> Reason.PREFERRED
        else -> null
    }

    /**
     * Whether Speak shows a microphone at all for [reason]. Never a broken one:
     * with no recogniser, no service, or no pack, tapping it can only fail, so
     * the fix takes its place. A refused mic still shows (tapping asks again),
     * and so does a past failure (voice may work now).
     */
    fun offersMic(reason: Reason?): Boolean = when (reason) {
        Reason.NO_RECOGNISER, Reason.SERVICE_OFF, Reason.SERVICE_MISSING,
        Reason.LANGUAGE_UNSUPPORTED, Reason.PACK_MISSING -> false
        else -> true
    }

    /**
     * The offline pack for [want] is KNOWN to be missing: the recogniser was
     * asked (for this language setting) and answered with a list that has no
     * pack for it. A probe that failed or timed out answers with nothing at
     * all, which is "unknown", never "missing" -- that phone keeps the mic.
     */
    fun packMissing(probed: Boolean, installed: List<String>, supported: List<String>, want: Locale): Boolean =
        probed && (installed.isNotEmpty() || supported.isNotEmpty()) &&
            pickRecognizerLanguage(installed, want) == null

    const val PREF_START_TYPING = "start_with_typing"
    private const val PREF_VOICE_FAILED_ON = "voice_failed_on"
    /** A voice session started and has not reported an outcome yet. */
    private const val PREF_SESSION_OPEN = "voice_session_open"
    /** Voice has produced words on this phone at least once. */
    private const val PREF_VOICE_WORKED = "voice_worked"

    /**
     * The 2.0 default for "Start with typing" when the person never set it:
     * typing for a new install, the mic for anyone whose voice has worked.
     */
    fun defaultPrefersTyping(voiceHasWorked: Boolean): Boolean = !voiceHasWorked

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("dailyvox", Context.MODE_PRIVATE)

    fun prefersTyping(context: Context): Boolean {
        val p = prefs(context)
        return if (p.contains(PREF_START_TYPING)) p.getBoolean(PREF_START_TYPING, false)
        else defaultPrefersTyping(p.getBoolean(PREF_VOICE_WORKED, false))
    }

    /**
     * Once, on the first 2.0 launch: someone upgrading whose journal already has
     * a spoken entry with words keeps the mic first. Run off the main thread.
     */
    fun migrateVoiceWorked(context: Context, hasTranscribedRecording: () -> Boolean) {
        val p = prefs(context)
        if (p.contains("tf2_checked")) return
        val worked = runCatching(hasTranscribedRecording).getOrDefault(false)
        p.edit().putBoolean("tf2_checked", true).apply { if (worked) putBoolean(PREF_VOICE_WORKED, true) }.apply()
    }

    fun setPrefersTyping(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(PREF_START_TYPING, on).apply()
    }

    fun voiceFailedOn(context: Context): LocalDate? =
        prefs(context).getString(PREF_VOICE_FAILED_ON, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** Any recorded failure, whatever the date: it lasts until voice produces words. */
    fun voiceFailed(context: Context): Boolean = voiceFailedOn(context) != null

    fun markSessionStarted(context: Context) {
        prefs(context).edit().putBoolean(PREF_SESSION_OPEN, true).apply()
    }

    fun sessionOpen(context: Context): Boolean = prefs(context).getBoolean(PREF_SESSION_OPEN, false)

    /** The person discarded the session, or it was a pocket tap: no verdict on voice. */
    fun closeSessionWithoutVerdict(context: Context) {
        prefs(context).edit().remove(PREF_SESSION_OPEN).apply()
    }

    /**
     * At launch: a session still open means the app went away mid-recording
     * (the reviewer whose recording "closes"). Counts as a failure.
     */
    fun recoverInterruptedSession(context: Context, today: LocalDate) {
        if (sessionOpen(context)) recordVoiceOutcome(context, producedWords = false, today = today)
    }

    /**
     * What a finished voice session produced. No words: remember today. Words:
     * forget it, because voice demonstrably works again.
     */
    fun recordVoiceOutcome(context: Context, producedWords: Boolean, today: LocalDate) {
        prefs(context).edit().apply {
            remove(PREF_SESSION_OPEN)
            if (producedWords) { remove(PREF_VOICE_FAILED_ON); putBoolean(PREF_VOICE_WORKED, true) }
            else putString(PREF_VOICE_FAILED_ON, today.toString())
        }.apply()
    }
}
