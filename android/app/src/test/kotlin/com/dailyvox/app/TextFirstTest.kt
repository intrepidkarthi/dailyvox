package com.dailyvox.app

import com.dailyvox.app.audio.VoiceStatus
import com.dailyvox.app.system.TextFirst
import com.dailyvox.app.system.TextFirst.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Speak's text-first rule (1.5 §4): each condition alone, and their order. */
class TextFirstTest {

    private fun decide(
        granted: Boolean = true,
        denied: Boolean = false,
        voice: VoiceStatus = VoiceStatus.READY,
        failed: Boolean = false,
        prefer: Boolean = false,
    ) = TextFirst.decide(granted, denied, voice, failed, prefer)

    @Test fun `voice that works leads with the mic`() {
        assertNull(decide())
        // A recogniser that has not said what it has: recording is the test.
        assertNull(decide(voice = VoiceStatus.UNCHECKED))
    }

    @Test fun `a refused microphone, including don't ask again, leads with typing`() =
        assertEquals(Reason.MIC_DENIED, decide(granted = false, denied = true))

    @Test fun `never asked is not refused`() = assertNull(decide(granted = false, denied = false))

    @Test fun `no on-device recogniser leads with typing`() =
        assertEquals(Reason.NO_RECOGNISER, decide(voice = VoiceStatus.NO_RECOGNISER))

    @Test fun `a speech service that is off or missing leads with typing (2_1)`() {
        assertEquals(Reason.SERVICE_OFF, decide(voice = VoiceStatus.SERVICE_OFF))
        assertEquals(Reason.SERVICE_MISSING, decide(voice = VoiceStatus.SERVICE_MISSING))
    }

    @Test fun `a missing offline pack leads with typing`() =
        assertEquals(Reason.PACK_MISSING, decide(voice = VoiceStatus.NEEDS_DOWNLOAD))

    @Test fun `a language the recogniser cannot do leads with typing (2_1)`() =
        assertEquals(Reason.LANGUAGE_UNSUPPORTED, decide(voice = VoiceStatus.LANGUAGE_UNSUPPORTED))

    @Test fun `a failed session leads with typing until voice works again (2_0)`() =
        assertEquals(Reason.VOICE_FAILED, decide(failed = true))

    @Test fun `a new install starts with typing, someone whose voice worked keeps the mic (2_0)`() {
        assertTrue(TextFirst.defaultPrefersTyping(voiceHasWorked = false))
        assertFalse(TextFirst.defaultPrefersTyping(voiceHasWorked = true))
    }

    @Test fun `the setting leads with typing`() = assertEquals(Reason.PREFERRED, decide(prefer = true))

    @Test fun `the most blocking reason is the one shown`() {
        // 2.1: a phone that cannot do voice outranks a refused microphone.
        assertEquals(Reason.NO_RECOGNISER, decide(granted = false, denied = true, voice = VoiceStatus.NO_RECOGNISER, failed = true, prefer = true))
        assertEquals(Reason.SERVICE_OFF, decide(granted = false, denied = true, voice = VoiceStatus.SERVICE_OFF))
        assertEquals(Reason.MIC_DENIED, decide(granted = false, denied = true, voice = VoiceStatus.NEEDS_DOWNLOAD, failed = true, prefer = true))
        assertEquals(Reason.PACK_MISSING, decide(voice = VoiceStatus.NEEDS_DOWNLOAD, failed = true, prefer = true))
        assertEquals(Reason.VOICE_FAILED, decide(failed = true, prefer = true))
    }

    @Test fun `never a mic that can only fail (2_1)`() {
        assertFalse(TextFirst.offersMic(Reason.NO_RECOGNISER))
        assertFalse(TextFirst.offersMic(Reason.SERVICE_OFF))
        assertFalse(TextFirst.offersMic(Reason.SERVICE_MISSING))
        assertFalse(TextFirst.offersMic(Reason.LANGUAGE_UNSUPPORTED))
        assertFalse(TextFirst.offersMic(Reason.PACK_MISSING))
        // Tapping asks again; voice may work now; the person chose typing.
        assertTrue(TextFirst.offersMic(Reason.MIC_DENIED))
        assertTrue(TextFirst.offersMic(Reason.VOICE_FAILED))
        assertTrue(TextFirst.offersMic(Reason.PREFERRED))
        assertTrue(TextFirst.offersMic(null))
    }

    @Test fun `a granted microphone is never the reason, whatever was refused before`() =
        assertNull(decide(granted = true, denied = true))

    @Test fun `the pack is missing only when the recogniser said so`() {
        val de = Locale.GERMANY
        // Asked, answered, no German: missing.
        assertTrue(TextFirst.packMissing(true, listOf("en-US"), listOf("de-DE"), de))
        assertTrue(TextFirst.packMissing(true, emptyList(), listOf("de-DE"), de))
        // German installed (any region): not missing.
        assertFalse(TextFirst.packMissing(true, listOf("de-AT"), emptyList(), de))
        // Never asked for this language, or a probe that answered nothing: unknown, keep the mic.
        assertFalse(TextFirst.packMissing(false, listOf("en-US"), emptyList(), de))
        assertFalse(TextFirst.packMissing(true, emptyList(), emptyList(), de))
    }
}
