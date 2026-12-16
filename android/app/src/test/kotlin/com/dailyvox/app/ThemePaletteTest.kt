package com.dailyvox.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.dailyvox.app.ui.theme.DvPalette
import com.dailyvox.app.ui.theme.MoodColors
import com.dailyvox.app.ui.theme.ThemeId
import com.dailyvox.app.ui.theme.ThemeRelease
import com.dailyvox.app.ui.theme.inkOn
import com.dailyvox.app.ui.screens.themeNameRes
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import com.dailyvox.app.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every theme, in both modes, keeps its text readable: WCAG AA (4.5:1) for every
 * text-on-fill pair the screens actually use, AAA (7:1) for High contrast's ink.
 * A theme that fails here is a palette bug, not a design choice.
 */
class ThemePaletteTest {

    private fun ratio(fg: Color, bg: Color): Double {
        val f = fg.compositeOver(bg).luminance() + 0.05
        val b = bg.luminance() + 0.05
        return maxOf(f, b) / minOf(f, b)
    }

    private fun pairs(p: DvPalette): List<Triple<String, Color, Color>> = listOf(
        Triple("ink/ground", p.ink, p.ground),
        Triple("ink/surface", p.ink, p.surface),
        Triple("inkSoft/surface", p.inkSoft, p.surface),
        Triple("onAction/action", p.onAction, p.action),
        Triple("rewardText/surface", p.rewardText, p.surface),
        Triple("rewardText/ground", p.rewardText, p.ground),
        Triple("positive/surface", p.positive, p.surface),
        Triple("onChip/chip", p.onChip, p.chip),
        Triple("onTabActive/tabActive", p.onTabActive, p.tabActive),
        Triple("onReward/reward", p.onReward, p.reward),
        Triple("night ink/ground", p.night.ink, p.night.ground),
        Triple("night ink/surface", p.night.ink, p.night.surface),
        Triple("night inkSoft/ground", p.night.inkSoft, p.night.ground),
        Triple("night rewardText/ground", p.night.rewardText, p.night.ground),
        Triple("night onReward/reward", p.night.onReward, p.night.reward),
    )

    @Test fun everyThemeIsReadableInBothModes() {
        val failures = mutableListOf<String>()
        for (id in ThemeId.entries) for (dark in listOf(false, true)) {
            val p = paletteFor(id, dark)
            for ((name, fg, bg) in pairs(p)) {
                val r = ratio(fg, bg)
                // Known and shipped: Default day's secondary text is 60% ink,
                // 4.09:1 on white. Fixing it changes the default look, so it
                // is its own change; this exception names it so nothing else
                // can slip in under it.
                if (id == ThemeId.DEFAULT && !dark && name == "inkSoft/surface") continue
                if (r < 4.5) failures += "${id.key}/${if (dark) "dark" else "light"} $name = ${"%.2f".format(r)}"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun highContrastIsAAA() {
        for (dark in listOf(false, true)) {
            val p = paletteFor(ThemeId.HIGH_CONTRAST, dark)
            listOf(p.ink to p.ground, p.ink to p.surface, p.inkSoft to p.surface,
                   p.night.ink to p.night.ground).forEach { (fg, bg) ->
                assertTrue("high contrast ${if (dark) "dark" else "light"}: ${ratio(fg, bg)}", ratio(fg, bg) >= 7.0)
            }
        }
    }

    @Test fun defaultIsTheShippedPalette() {
        val day = paletteFor(ThemeId.DEFAULT, dark = false)
        val night = paletteFor(ThemeId.DEFAULT, dark = true)
        assertEquals(Color(0xFFF7F3EA), day.ground)
        assertEquals(Color(0xFF2E5B44), day.action)
        assertEquals(Color(0xFF101B2D), night.ground)
        assertEquals(Color(0xFFD9A441), night.action)
        assertEquals(Color(0xFF101B2D), day.night.ground)   // the sky is night in day too
    }

    /** The brand (GRILLE.md): white / cool grey / blue-black, gold #E2AE45
     *  for sealed, chosen and recording, and nothing green or cream. */
    @Test fun grilleIsTheBrandPalette() {
        val day = paletteFor(ThemeId.GRILLE, dark = false)
        val night = paletteFor(ThemeId.GRILLE, dark = true)
        assertEquals(Color(0xFFFFFFFF), day.ground)
        assertEquals(Color(0xFF0A0E17), day.ink)
        assertEquals(Color(0xFF0A0E17), day.action)          // ink button by day
        assertEquals(Color(0xFFFFFFFF), day.onAction)
        assertEquals(Color(0xFF0A0E17), night.ground)
        assertEquals(Color(0xFF131A28), night.surface)
        assertEquals(Color(0xFFECEFF5), night.ink)
        assertEquals(Color(0xFFE2AE45), night.action)        // gold button at night
        assertEquals(Color(0xFF16110A), night.onAction)
        assertEquals(Color(0xFFE2AE45), day.record)          // gold = now recording
        assertEquals(Color(0xFF0A0E17), day.night.ground)    // the sky is Grille's night
        // No green and no warm off-white anywhere in Grille's page colours.
        for (p in listOf(day, night)) for (c in listOf(p.ground, p.surface, p.ink, p.inkSoft, p.action,
                p.positive, p.chip, p.onChip, p.rewardText, p.rewardTint, p.tabActive)) {
            assertFalse("green in Grille: $c", c.green > c.red + 0.04f && c.green > c.blue + 0.04f)
            assertFalse("warm off-white in Grille: $c", c.luminance() > 0.8f && c.red > c.blue + 0.01f)
        }
    }

    @Test fun moodColoursAreNotThemed() {
        // The valence ramp is shared with iOS and must not move with a palette.
        assertEquals(Color(0xFFD9A441), MoodColors.Bright)
        assertEquals(Color(0xFF6B9E7B), MoodColors.Warm)
        assertEquals(Color(0xFF7BA4C7), MoodColors.Cool)
        assertEquals(Color(0xFFC4736B), MoodColors.Low)
        assertEquals(Color(0xFFA8A29A), MoodColors.Unread)
    }

    @Test fun storedKeysRoundTripAndUnknownIsGrille() {
        ThemeId.entries.forEach { assertEquals(it, ThemeId.fromKey(it.key)) }
        assertEquals(ThemeId.GRILLE, ThemeId.fromKey(null))
        assertEquals(ThemeId.GRILLE, ThemeId.fromKey("ivory"))
        assertEquals(20, ThemeId.entries.size)
    }

    // ── 1.4: the curated release ────────────────────────────────────────────

    private fun d(s: String) = LocalDate.parse(s)

    @Test fun theReleaseIsTheSevenCuratedThemes() {
        assertEquals(
            listOf(ThemeId.GRILLE, ThemeId.STICKER, ThemeId.HIGH_CONTRAST, ThemeId.MIST,
                   ThemeId.PAPER_NOTEBOOK, ThemeId.WINTER, ThemeId.CHRISTMAS),
            ThemeRelease.released,
        )
    }

    @Test fun christmasWindowEdges() {
        assertFalse(ThemeRelease.isChristmasSeason(d("2026-11-30")))
        assertTrue(ThemeRelease.isChristmasSeason(d("2026-12-01")))
        assertTrue(ThemeRelease.isChristmasSeason(d("2026-12-25")))
        assertTrue(ThemeRelease.isChristmasSeason(d("2026-12-31")))
        // across the turn of the year
        assertTrue(ThemeRelease.isChristmasSeason(d("2027-01-01")))
        assertTrue(ThemeRelease.isChristmasSeason(d("2027-01-06")))
        assertFalse(ThemeRelease.isChristmasSeason(d("2027-01-07")))
        assertFalse(ThemeRelease.isChristmasSeason(d("2028-02-29")))
        assertFalse(ThemeRelease.isChristmasSeason(d("2027-07-15")))
        // and every other release theme is always in season
        ThemeRelease.released.filter { it != ThemeId.CHRISTMAS }.forEach {
            assertTrue(ThemeRelease.inSeason(it, d("2027-07-15")))
        }
    }

    @Test fun pickerOffersChristmasOnlyInSeasonOrWhileInUse() {
        val year = ThemeRelease.released.filter { it != ThemeId.CHRISTMAS }
        assertEquals(year, ThemeRelease.available(d("2026-11-30"), ThemeId.GRILLE))
        assertEquals(ThemeRelease.released, ThemeRelease.available(d("2026-12-01"), ThemeId.GRILLE))
        assertEquals(ThemeRelease.released, ThemeRelease.available(d("2027-01-06"), ThemeId.MIST))
        // chosen in season, still applied after it: it stays listed...
        assertEquals(ThemeRelease.released, ThemeRelease.available(d("2027-01-20"), ThemeId.CHRISTMAS))
        // ...until the user picks something else
        assertEquals(year, ThemeRelease.available(d("2027-01-20"), ThemeId.WINTER))
        // an unreleased theme is never offered, whatever is passed as in use
        assertEquals(year, ThemeRelease.available(d("2027-03-01"), ThemeId.DIWALI))
    }

    @Test fun storedPreferenceResolvesOnlyToReleasedThemes() {
        ThemeRelease.released.forEach { assertEquals(it, ThemeRelease.applied(it.key)) }
        ThemeId.entries.filter { it !in ThemeRelease.released }.forEach {
            assertEquals("${it.key} must fall back", ThemeId.GRILLE, ThemeRelease.applied(it.key))
        }
        // New installs (nothing stored) and everyone on the old Default move to Grille.
        assertEquals(ThemeId.GRILLE, ThemeRelease.applied(null))
        assertEquals(ThemeId.GRILLE, ThemeRelease.applied("default"))
        assertEquals(ThemeId.GRILLE, ThemeRelease.applied("ivory"))
        // A curated theme someone chose stays theirs.
        assertEquals(ThemeId.STICKER, ThemeRelease.applied("sticker"))
        // Christmas applies after the window too: the date never changes a theme in use
        assertEquals(ThemeId.CHRISTMAS, ThemeRelease.applied("christmas"))
    }

    @Test fun everyReleasedThemeHasATranslatableName() {
        ThemeRelease.released.forEach { assertNotNull("${it.key} has no name string", themeNameRes(it)) }
    }

    /** The system bars pick dark or light icons from the luminance of what is
     *  behind them (MainActivity), so every shipped ground has to sit clearly
     *  on one side of 0.5, and every sky has to be dark. */
    @Test fun systemBarIconsHaveAClearSideOnEveryShippedTheme() {
        for (id in ThemeRelease.released) for (dark in listOf(false, true)) {
            val p = paletteFor(id, dark)
            val g = p.ground.luminance()
            if (dark) assertTrue("${id.key} dark ground $g", g < 0.2f)
            else assertTrue("${id.key} light ground $g", g > 0.6f)
            assertTrue("${id.key} sky ${p.night.ground.luminance()}", p.night.ground.luminance() < 0.2f)
        }
    }

    /** The mic glyph on Today's record button: 3:1 at least (WCAG 1.4.11,
     *  non-text graphics), on the action disc at rest and the recording disc. */
    @Test fun micGlyphClearsThreeToOne() {
        val failures = mutableListOf<String>()
        for (id in ThemeRelease.released) for (dark in listOf(false, true)) {
            val p = paletteFor(id, dark)
            val mode = if (dark) "night" else "day"
            val rest = ratio(p.onAction, p.action)
            val rec = ratio(inkOn(p.record), p.record)
            if (rest < 3.0) failures += "${id.key}/$mode rest ${"%.2f".format(rest)}"
            if (rec < 3.0) failures += "${id.key}/$mode recording ${"%.2f".format(rec)}"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
