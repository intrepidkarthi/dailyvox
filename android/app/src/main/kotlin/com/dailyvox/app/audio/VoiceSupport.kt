package com.dailyvox.app.audio

import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Whether voice can work on this phone, decided BEFORE the mic is shown.
 *
 * The Play reviews (Galaxy A55, A56, S21 FE, Redmi 13C, Redmi Note 13) all
 * read the same: tap the mic, nothing works. Three different phones sit behind
 * that sentence, and the app treated them as one:
 *
 *  - No on-device recogniser at all. `isOnDeviceRecognitionAvailable` reads the
 *    framework's `config_defaultOnDeviceSpeechRecognitionService`, which the
 *    PHONE MAKER sets. Left empty, no download or setting can make
 *    `createOnDeviceSpeechRecognizer` work -- yet the app said "no offline
 *    speech pack is installed" and offered a download that fails at once.
 *  - A recogniser the maker configured, but whose app is disabled or not
 *    installed (Speech Recognition & Synthesis switched off on a Galaxy, say).
 *    Fixable, by the user, in one place: that app's page.
 *  - A recogniser with no pack for the language spoken. Fixable by download.
 *
 * Everything here is pure so the rules run on the JVM; [RecogniserService]
 * gathers the facts from the phone.
 */
enum class ServiceState {
    ENABLED,
    /** Installed, but turned off by the user or the maker. */
    DISABLED,
    /** The maker named a package for on-device speech and it is not on the phone. */
    MISSING,
    /** Could not be read; treated as nothing to fix. */
    UNKNOWN,
}

data class RecogniserFacts(
    /** SpeechRecognizer.isOnDeviceRecognitionAvailable. */
    val onDeviceAvailable: Boolean,
    /** Package of the maker's configured on-device service, or null when the maker set none. */
    val servicePackage: String?,
    val serviceState: ServiceState,
    /**
     * What checkRecognitionSupport said is installed, or null when it has not
     * answered for this language setting (never ran, timed out, or errored).
     */
    val installed: List<String>?,
    /** Downloadable (supported + pending) packs, as it reported them. */
    val supported: List<String> = emptyList(),
)

enum class VoiceStatus {
    /** A pack for the language spoken is installed. */
    READY,
    /** A recogniser exists and has not said what it has. Recording is the test. */
    UNCHECKED,
    /** Supported here, pack not downloaded yet: offer triggerModelDownload. */
    NEEDS_DOWNLOAD,
    /** The recogniser listed what it can do, and the language spoken is not in it. */
    LANGUAGE_UNSUPPORTED,
    /** The maker's speech service is installed and turned off. */
    SERVICE_OFF,
    /** The maker's speech service is named in the system config and not installed, or too old to serve it. */
    SERVICE_MISSING,
    /** No on-device recogniser, and nothing the user can install fixes that. */
    NO_RECOGNISER;

    /** A mic on screen in this state is a mic that works, or might. */
    val micUsable: Boolean get() = this == READY || this == UNCHECKED
}

/** Where a fix lives, most specific first. Tried in order until one opens. */
enum class FixRoute {
    /** The recognition service's own settings activity, from its android.speech meta-data. */
    SERVICE_SETTINGS,
    /** Android's app page for the service package: enable it, update it. */
    APP_DETAILS,
    /** The service's store listing (market://), for a Google service that is missing or old. */
    STORE_LISTING,
    /** Settings › Voice input, where one exists. */
    VOICE_INPUT_SETTINGS,
    /** Settings › Languages, the screen every phone has. */
    LANGUAGE_SETTINGS,
}

/** A recogniser error code, read for what the user can do about it. */
enum class SpeechFailure {
    /** 12/13: no pack for the language asked for. */
    LANGUAGE,
    /** 11: the service process went away mid-session. Seen on OEM builds that kill it. */
    SERVICE_STOPPED,
    /** 10: the service refused more sessions for now. */
    TOO_MANY_REQUESTS,
    /** 8: another session holds the recogniser (often our own, not yet torn down). */
    BUSY,
    /** 5: the session was torn down on the client side before it started. */
    CLIENT,
    /** 6/7: no speech, or speech too unclear to match. */
    NOTHING_HEARD,
    /** 3: the microphone stopped feeding audio. */
    AUDIO,
    /** 9: the microphone permission was revoked. */
    PERMISSION,
    /** 1/2/4: the recogniser tried the network, which DailyVox never allows. */
    WANTED_NETWORK,
    /** 14/15 and anything new. */
    OTHER,
}

object VoiceSupport {

    fun assess(f: RecogniserFacts, want: Locale): VoiceStatus = when {
        f.onDeviceAvailable -> {
            val installed = f.installed
            when {
                installed == null -> VoiceStatus.UNCHECKED
                // An answer with nothing in it is a recogniser that would not
                // say, not one that has nothing: the recording itself decides.
                installed.isEmpty() && f.supported.isEmpty() -> VoiceStatus.UNCHECKED
                pickRecognizerLanguage(installed, want) != null -> VoiceStatus.READY
                f.supported.isEmpty() ||
                    f.supported.any { LanguageTags.sameLanguage(it, want.toLanguageTag()) } -> VoiceStatus.NEEDS_DOWNLOAD
                else -> VoiceStatus.LANGUAGE_UNSUPPORTED
            }
        }
        f.servicePackage != null && f.serviceState == ServiceState.DISABLED -> VoiceStatus.SERVICE_OFF
        // Not installed, or installed without the component the maker's config
        // names -- an old build of the speech app. The store fixes both.
        f.servicePackage != null &&
            (f.serviceState == ServiceState.MISSING || f.serviceState == ServiceState.ENABLED) -> VoiceStatus.SERVICE_MISSING
        else -> VoiceStatus.NO_RECOGNISER
    }

    fun classify(code: Int): SpeechFailure = when (code) {
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> SpeechFailure.LANGUAGE
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> SpeechFailure.SERVICE_STOPPED
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> SpeechFailure.TOO_MANY_REQUESTS
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SpeechFailure.BUSY
        SpeechRecognizer.ERROR_CLIENT -> SpeechFailure.CLIENT
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechFailure.NOTHING_HEARD
        SpeechRecognizer.ERROR_AUDIO -> SpeechFailure.AUDIO
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechFailure.PERMISSION
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER -> SpeechFailure.WANTED_NETWORK
        else -> SpeechFailure.OTHER
    }

    /**
     * Start a fresh session once, silently, before showing a card. Only the
     * transient faults: a service that restarted, a refusal that clears in a
     * second, a session of ours still tearing down. Never a language or
     * permission fault, where a retry is the same failure twice.
     */
    fun retryable(f: SpeechFailure): Boolean = f == SpeechFailure.SERVICE_STOPPED ||
        f == SpeechFailure.TOO_MANY_REQUESTS || f == SpeechFailure.BUSY || f == SpeechFailure.CLIENT

    /** How long to wait before that retry. */
    fun retryDelayMs(f: SpeechFailure): Long = if (f == SpeechFailure.TOO_MANY_REQUESTS) 1_500L else 400L

    /** Where to send someone to fix [s]. Empty: there is nothing to open. */
    fun routes(s: VoiceStatus): List<FixRoute> = when (s) {
        VoiceStatus.SERVICE_OFF -> listOf(FixRoute.APP_DETAILS)
        VoiceStatus.SERVICE_MISSING -> listOf(FixRoute.STORE_LISTING, FixRoute.APP_DETAILS)
        VoiceStatus.NEEDS_DOWNLOAD, VoiceStatus.LANGUAGE_UNSUPPORTED, VoiceStatus.UNCHECKED -> PACK_ROUTES
        VoiceStatus.READY -> PACK_ROUTES
        VoiceStatus.NO_RECOGNISER -> emptyList()
    }

    /** Where a fix lives for a failure mid-session. */
    fun routes(f: SpeechFailure): List<FixRoute> = when (f) {
        SpeechFailure.SERVICE_STOPPED -> listOf(FixRoute.APP_DETAILS, FixRoute.SERVICE_SETTINGS)
        SpeechFailure.LANGUAGE, SpeechFailure.WANTED_NETWORK -> PACK_ROUTES
        else -> emptyList()
    }

    /**
     * For a language pack: the service's own settings first. On a Galaxy the
     * configured service is often Google's Speech Recognition & Synthesis, not
     * the "default voice input" Samsung's settings show, so Voice input is only
     * the second stop; Languages is the screen every phone has.
     */
    val PACK_ROUTES = listOf(
        FixRoute.SERVICE_SETTINGS,
        FixRoute.VOICE_INPUT_SETTINGS,
        FixRoute.APP_DETAILS,
        FixRoute.LANGUAGE_SETTINGS,
    )

    /** "Google" for Google's services, for the download copy; null for anyone else's. */
    fun providerName(servicePackage: String?): String? =
        servicePackage?.takeIf { it.startsWith("com.google.") }?.let { "Google" }

    /** Only Google's speech packages are Play listings; a maker's own service is not. */
    fun hasStoreListing(servicePackage: String?): Boolean =
        servicePackage == "com.google.android.tts" || servicePackage == "com.google.android.as"

    /** The package of a flattened ComponentName ("pkg/.Cls"), or null when blank. */
    fun packageOf(flattened: String?): String? =
        flattened?.trim()?.takeIf { it.isNotEmpty() }?.substringBefore('/')?.takeIf { it.isNotEmpty() }
}
