package com.dailyvox.app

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
        recogniser: Boolean = true,
        packMissing: Boolean = false,
        failed: Boolean = false,
        prefer: Boolean = false,
    ) = TextFirst.decide(granted, denied, recogniser, packMissing, failed, prefer)

    @Test fun `voice that works leads with the mic`() = assertNull(decide())

    @Test fun `a refused microphone, including don't ask again, leads with typing`() =
        assertEquals(Reason.MIC_DENIED, decide(granted = false, denied = true))

    @Test fun `never asked is not refused`() = assertNull(decide(granted = false, denied = false))

    @Test fun `no on-device recogniser leads with typing`() =
        assertEquals(Reason.NO_RECOGNISER, decide(recogniser = false))

    @Test fun `a missing offline pack leads with typing`() =
        assertEquals(Reason.PACK_MISSING, decide(packMissing = true))

    @Test fun `a failed session leads with typing until voice works again (2_0)`() =
        assertEquals(Reason.VOICE_FAILED, decide(failed = true))

    @Test fun `a new install starts with typing, someone whose voice worked keeps the mic (2_0)`() {
        assertTrue(TextFirst.defaultPrefersTyping(voiceHasWorked = false))
        assertFalse(TextFirst.defaultPrefersTyping(voiceHasWorked = true))
    }

    @Test fun `the setting leads with typing`() = assertEquals(Reason.PREFERRED, decide(prefer = true))

    @Test fun `the most blocking reason is the one shown`() {
        assertEquals(Reason.MIC_DENIED, decide(granted = false, denied = true, recogniser = false, packMissing = true, failed = true, prefer = true))
        assertEquals(Reason.NO_RECOGNISER, decide(recogniser = false, packMissing = true, failed = true, prefer = true))
        assertEquals(Reason.PACK_MISSING, decide(packMissing = true, failed = true, prefer = true))
        assertEquals(Reason.VOICE_FAILED, decide(failed = true, prefer = true))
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
