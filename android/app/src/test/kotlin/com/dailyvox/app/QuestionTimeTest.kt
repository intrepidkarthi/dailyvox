package com.dailyvox.app

import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.dailyvox.app.ui.screens.QuestionTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The question of the day agrees with the greeting about the time of day. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuestionTimeTest {

    @Test fun daytimeIsTheGreetingsMorningAndAfternoon() {
        assertFalse(QuestionTime.isDaytime(4))   // "Still up"
        assertTrue(QuestionTime.isDaytime(5))    // "Good morning"
        assertTrue(QuestionTime.isDaytime(16))   // "Good afternoon"
        assertFalse(QuestionTime.isDaytime(17))  // "Good evening"
        assertFalse(QuestionTime.isDaytime(23))
    }

    @Test fun tonightQuestionsSwapOnlyInDaytime() {
        assertEquals(0, QuestionTime.daytimeVariant(6, 14))
        assertEquals(1, QuestionTime.daytimeVariant(15, 9))
        assertNull(QuestionTime.daytimeVariant(6, 21))
        assertNull(QuestionTime.daytimeVariant(15, 2))
        assertNull(QuestionTime.daytimeVariant(0, 14))
    }

    /** In every language, the only everyday questions with evening words are
     *  the ones that have a daytime wording, and no daytime wording has one. */
    @Test fun everyLanguageAgreesWithTheGreeting() {
        val evening = Regex("(?i)tonight|this evening|abend|nacht|noche|soir|nuit|stasera|sera\\b|notte|noite")
        for (tag in listOf("en-US", "de-DE", "es-ES", "fr-FR", "it-IT", "pt-BR")) {
            val config = Configuration(ApplicationProvider.getApplicationContext<android.content.Context>().resources.configuration)
            config.setLocale(Locale.forLanguageTag(tag))
            val r = ApplicationProvider.getApplicationContext<android.content.Context>()
                .createConfigurationContext(config).resources
            val everyday = r.getStringArray(R.array.daily_questions)
            val daytime = r.getStringArray(R.array.daily_questions_daytime)
            assertEquals(tag, QuestionTime.EVENING_WORDED.size, daytime.size)
            everyday.forEachIndexed { i, q ->
                if (evening.containsMatchIn(q)) assertTrue("$tag #$i \"$q\" has no daytime wording", i in QuestionTime.EVENING_WORDED)
            }
            daytime.forEach { assertFalse("$tag \"$it\"", evening.containsMatchIn(it)) }
        }
    }
}
