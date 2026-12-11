package com.dailyvox.app.system

import android.content.Context
import com.dailyvox.app.audio.pickRecognizerLanguage
import java.time.LocalDate
import java.util.Locale

/**
 * Speak, text first (1.5): when voice cannot work on this phone, the typing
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
 */
object TextFirst {

    /** Why Speak starts with typing. Null from [decide] means mic first. */
    enum class Reason {
        /** The microphone was refused, including "don't ask again". */
        MIC_DENIED,
        /** No on-device recogniser on this phone (isOnDeviceRecognitionAvailable is false). */
        NO_RECOGNISER,
        /** The offline pack for the speaking language is not installed. */
        PACK_MISSING,
        /** Voice failed earlier today and produced no words. Lasts until midnight. */
        VOICE_FAILED,
        /** Settings › Start with typing. */
        PREFERRED,
    }

    /**
     * The first reason that applies, in order of how much it blocks voice.
     *
     * [micDenied] is a refusal the user gave, not "never asked": a fresh
     * install still leads with the mic and asks for it at the first tap.
     */
    fun decide(
        micGranted: Boolean,
        micDenied: Boolean,
        recogniserAvailable: Boolean,
        packMissing: Boolean,
        voiceFailedOn: LocalDate?,
        today: LocalDate,
        preferTyping: Boolean,
    ): Reason? = when {
        !micGranted && micDenied -> Reason.MIC_DENIED
        !recogniserAvailable -> Reason.NO_RECOGNISER
        packMissing -> Reason.PACK_MISSING
        voiceFailedOn == today -> Reason.VOICE_FAILED
        preferTyping -> Reason.PREFERRED
        else -> null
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

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("dailyvox", Context.MODE_PRIVATE)

    fun prefersTyping(context: Context): Boolean = prefs(context).getBoolean(PREF_START_TYPING, false)

    fun setPrefersTyping(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(PREF_START_TYPING, on).apply()
    }

    fun voiceFailedOn(context: Context): LocalDate? =
        prefs(context).getString(PREF_VOICE_FAILED_ON, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * What a finished voice session produced. No words: remember today. Words:
     * forget it, because voice demonstrably works again.
     */
    fun recordVoiceOutcome(context: Context, producedWords: Boolean, today: LocalDate) {
        prefs(context).edit().apply {
            if (producedWords) remove(PREF_VOICE_FAILED_ON) else putString(PREF_VOICE_FAILED_ON, today.toString())
        }.apply()
    }
}
