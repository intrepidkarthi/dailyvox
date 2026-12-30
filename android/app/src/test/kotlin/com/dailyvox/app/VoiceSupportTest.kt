package com.dailyvox.app

import android.speech.SpeechRecognizer
import com.dailyvox.app.audio.FixRoute
import com.dailyvox.app.audio.RecogniserFacts
import com.dailyvox.app.audio.ServiceState
import com.dailyvox.app.audio.SpeechFailure
import com.dailyvox.app.audio.VoiceStatus
import com.dailyvox.app.audio.VoiceSupport
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.1, after the Galaxy and Redmi reviews: whether the mic can work is decided
 * before it is shown, and every recogniser error reads as what the user can do.
 */
class VoiceSupportTest {

    private val en = Locale.US
    private val de = Locale.GERMANY

    private fun facts(
        available: Boolean = true,
        pkg: String? = "com.google.android.tts",
        state: ServiceState = ServiceState.ENABLED,
        installed: List<String>? = listOf("en-US"),
        supported: List<String> = emptyList(),
    ) = RecogniserFacts(available, pkg, state, installed, supported)

    // ── capability ──────────────────────────────────────────────────────────

    @Test fun `an installed pack for the language spoken is ready`() {
        assertEquals(VoiceStatus.READY, VoiceSupport.assess(facts(), en))
        // Region-insensitive, as the session picks it (en-IN phone, en-US pack).
        assertEquals(VoiceStatus.READY, VoiceSupport.assess(facts(), Locale.forLanguageTag("en-IN")))
    }

    @Test fun `a recogniser that has not answered is unchecked, and keeps the mic`() {
        assertEquals(VoiceStatus.UNCHECKED, VoiceSupport.assess(facts(installed = null), en))
        // Answered with nothing at all: it would not say, not "has nothing".
        assertEquals(VoiceStatus.UNCHECKED, VoiceSupport.assess(facts(installed = emptyList()), en))
        assertTrue(VoiceStatus.UNCHECKED.micUsable)
        assertTrue(VoiceStatus.READY.micUsable)
    }

    @Test fun `supported but not installed offers the download`() {
        assertEquals(VoiceStatus.NEEDS_DOWNLOAD,
            VoiceSupport.assess(facts(installed = listOf("en-US"), supported = listOf("de-DE", "fr-FR")), de))
        assertEquals(VoiceStatus.NEEDS_DOWNLOAD,
            VoiceSupport.assess(facts(installed = emptyList(), supported = listOf("de-DE")), de))
        // Installed list but no supported list (pre-1.3 style answer): a download may still help.
        assertEquals(VoiceStatus.NEEDS_DOWNLOAD, VoiceSupport.assess(facts(installed = listOf("en-US")), de))
        assertFalse(VoiceStatus.NEEDS_DOWNLOAD.micUsable)
    }

    @Test fun `a language the recogniser does not list is unsupported, not a download`() {
        assertEquals(VoiceStatus.LANGUAGE_UNSUPPORTED,
            VoiceSupport.assess(facts(installed = listOf("en-US"), supported = listOf("fr-FR")), de))
    }

    @Test fun `no on-device recogniser and no service to blame is a dead end, not a download`() {
        val none = facts(available = false, pkg = null, state = ServiceState.UNKNOWN, installed = null)
        assertEquals(VoiceStatus.NO_RECOGNISER, VoiceSupport.assess(none, en))
        assertTrue(VoiceSupport.routes(VoiceStatus.NO_RECOGNISER).isEmpty())
        assertFalse(VoiceStatus.NO_RECOGNISER.micUsable)
        // A stale probe cache does not resurrect a recogniser that is gone.
        assertEquals(VoiceStatus.NO_RECOGNISER,
            VoiceSupport.assess(none.copy(installed = listOf("en-US")), en))
        // A service package that could not be read is nothing to send anyone to.
        assertEquals(VoiceStatus.NO_RECOGNISER,
            VoiceSupport.assess(facts(available = false, state = ServiceState.UNKNOWN), en))
    }

    @Test fun `a configured service that is switched off sends you to its app page`() {
        val off = facts(available = false, state = ServiceState.DISABLED)
        assertEquals(VoiceStatus.SERVICE_OFF, VoiceSupport.assess(off, en))
        assertEquals(listOf(FixRoute.APP_DETAILS), VoiceSupport.routes(VoiceStatus.SERVICE_OFF))
    }

    @Test fun `a configured service that is not installed, or too old, sends you to its store listing`() {
        val missing = facts(available = false, state = ServiceState.MISSING, installed = null)
        assertEquals(VoiceStatus.SERVICE_MISSING, VoiceSupport.assess(missing, en))
        // Installed and on, but without the component the config names: an old build.
        assertEquals(VoiceStatus.SERVICE_MISSING, VoiceSupport.assess(facts(available = false, state = ServiceState.ENABLED), en))
        assertEquals(FixRoute.STORE_LISTING, VoiceSupport.routes(VoiceStatus.SERVICE_MISSING).first())
        // A maker's own service is not a Play listing; only Google's two are.
        assertTrue(VoiceSupport.hasStoreListing("com.google.android.tts"))
        assertFalse(VoiceSupport.hasStoreListing("com.samsung.android.bixby.agent"))
        assertFalse(VoiceSupport.hasStoreListing(null))
    }

    @Test fun `a pack is fixed in the service's own settings first, Languages last`() {
        val r = VoiceSupport.routes(VoiceStatus.NEEDS_DOWNLOAD)
        assertEquals(FixRoute.SERVICE_SETTINGS, r.first())
        assertEquals(FixRoute.LANGUAGE_SETTINGS, r.last())
        assertTrue(FixRoute.VOICE_INPUT_SETTINGS in r)
    }

    @Test fun `the provider is named from the on-device service, not the voice-input default`() {
        assertEquals("Google", VoiceSupport.providerName("com.google.android.tts"))
        assertEquals("Google", VoiceSupport.providerName("com.google.android.as"))
        assertNull(VoiceSupport.providerName("com.samsung.android.bixby.agent"))
        assertNull(VoiceSupport.providerName(null))
    }

    @Test fun `component strings reduce to their package`() {
        assertEquals("com.google.android.tts",
            VoiceSupport.packageOf("com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService"))
        assertEquals("com.google.android.as", VoiceSupport.packageOf("com.google.android.as/.Svc"))
        assertNull(VoiceSupport.packageOf(""))
        assertNull(VoiceSupport.packageOf("   "))
        assertNull(VoiceSupport.packageOf(null))
    }

    // ── errors ──────────────────────────────────────────────────────────────

    @Test fun `every documented error code maps to something specific`() {
        val expected = mapOf(
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT to SpeechFailure.WANTED_NETWORK,
            SpeechRecognizer.ERROR_NETWORK to SpeechFailure.WANTED_NETWORK,
            SpeechRecognizer.ERROR_AUDIO to SpeechFailure.AUDIO,
            SpeechRecognizer.ERROR_SERVER to SpeechFailure.WANTED_NETWORK,
            SpeechRecognizer.ERROR_CLIENT to SpeechFailure.CLIENT,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT to SpeechFailure.NOTHING_HEARD,
            SpeechRecognizer.ERROR_NO_MATCH to SpeechFailure.NOTHING_HEARD,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY to SpeechFailure.BUSY,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS to SpeechFailure.PERMISSION,
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS to SpeechFailure.TOO_MANY_REQUESTS,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED to SpeechFailure.SERVICE_STOPPED,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED to SpeechFailure.LANGUAGE,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE to SpeechFailure.LANGUAGE,
        )
        expected.forEach { (code, failure) -> assertEquals("code $code", failure, VoiceSupport.classify(code)) }
        assertEquals(SpeechFailure.OTHER, VoiceSupport.classify(14))
        assertEquals(SpeechFailure.OTHER, VoiceSupport.classify(999))
    }

    @Test fun `a disconnected service is not called a network attempt`() {
        // 11 used to share the "wanted to use the internet" card.
        assertEquals(SpeechFailure.SERVICE_STOPPED, VoiceSupport.classify(SpeechRecognizer.ERROR_SERVER_DISCONNECTED))
        assertEquals(FixRoute.APP_DETAILS, VoiceSupport.routes(SpeechFailure.SERVICE_STOPPED).first())
    }

    @Test fun `only transient faults are retried, and only those`() {
        assertTrue(VoiceSupport.retryable(SpeechFailure.SERVICE_STOPPED))
        assertTrue(VoiceSupport.retryable(SpeechFailure.TOO_MANY_REQUESTS))
        assertTrue(VoiceSupport.retryable(SpeechFailure.BUSY))
        assertTrue(VoiceSupport.retryable(SpeechFailure.CLIENT))
        listOf(SpeechFailure.LANGUAGE, SpeechFailure.PERMISSION, SpeechFailure.NOTHING_HEARD,
               SpeechFailure.AUDIO, SpeechFailure.WANTED_NETWORK, SpeechFailure.OTHER)
            .forEach { assertFalse("$it", VoiceSupport.retryable(it)) }
    }

    @Test fun `too many requests waits longer before its retry`() {
        assertTrue(VoiceSupport.retryDelayMs(SpeechFailure.TOO_MANY_REQUESTS) > VoiceSupport.retryDelayMs(SpeechFailure.SERVICE_STOPPED))
    }

    @Test fun `language and network faults point at the pack, the rest at nothing`() {
        assertEquals(VoiceSupport.PACK_ROUTES, VoiceSupport.routes(SpeechFailure.LANGUAGE))
        assertEquals(VoiceSupport.PACK_ROUTES, VoiceSupport.routes(SpeechFailure.WANTED_NETWORK))
        assertTrue(VoiceSupport.routes(SpeechFailure.NOTHING_HEARD).isEmpty())
        assertTrue(VoiceSupport.routes(SpeechFailure.TOO_MANY_REQUESTS).isEmpty())
    }
}
