package com.dailyvox.app

import com.dailyvox.app.ui.components.LetterPose
import com.dailyvox.app.ui.components.LetterState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The letter's end states, which reduced motion and the screenshot build show at once. */
class SealedLetterTest {

    @Test fun openLetterHasNoSealAndFlapStandsUp() {
        val p = LetterPose.end(LetterState.Open)
        assertTrue(p.flap < 0f)
        assertEquals(0f, p.seal)
        assertEquals(0f, p.note)
    }

    @Test fun sealedLetterIsClosedWithIntactSeal() {
        val p = LetterPose.end(LetterState.Sealed)
        assertEquals(1f, p.flap)
        assertEquals(1f, p.seal)
        assertEquals(0f, p.melt)
        assertEquals(0f, p.note)
    }

    @Test fun openedLetterHasMeltedSealAndRisenNote() {
        val p = LetterPose.end(LetterState.Opening)
        assertTrue(p.flap < 0f)
        assertEquals(1f, p.melt)
        assertEquals(1f, p.note)
    }

    @Test fun animatedOpeningStartsSealed() {
        assertEquals(LetterPose.end(LetterState.Sealed), LetterPose.sealed)
    }
}
