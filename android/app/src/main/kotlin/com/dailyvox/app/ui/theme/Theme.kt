package com.dailyvox.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

// Dynamic colour is deliberately absent, not forgotten.
//
// Material is explicit that dynamic colour is replace-everything -- "the actual
// colors may change, the color role mappings remain the same" -- so there is no
// setting where it leaves the brand hues alone. The design spec reaches the same
// conclusion independently: "Dynamic colour: off by default; opt-in accent only,
// never applied to the constellation."
//
// When the opt-in ships it belongs behind a user preference, and it must never
// reach the sky.

/** Map a palette onto Material's roles. Green-acts / gold-rewards survives the
 *  mapping: the actor goes to primary, the reward only to secondary, so Material
 *  never hands gold to a component that asks for the action colour. Error stays
 *  the one fixed red: it is read as text ("Delete") and must not drift with a
 *  theme's paler recording disc. */
private fun DvPalette.toScheme(grille: Boolean) =
    if (grille) grilleScheme(this)
    else if (isNight) darkColorScheme(
        primary = action, onPrimary = onAction,
        secondary = reward, onSecondary = ground,
        background = ground, onBackground = ink,
        surface = surface, onSurface = ink,
        surfaceVariant = chip, onSurfaceVariant = inkSoft,
        tertiary = positive,
        error = RecordRed,
    ) else lightColorScheme(
        primary = action, onPrimary = onAction,
        secondary = reward, onSecondary = ink,
        background = ground, onBackground = ink,
        surface = surface, onSurface = ink,
        surfaceVariant = chip, onSurfaceVariant = inkSoft,
        tertiary = positive,
        error = RecordRed,
    )

/** Grille fills every role Material reads, so no stock component (a sheet, a
 *  date picker, a text field) falls back to Material's lavender or a tinted
 *  surface: containers are the white / raise surface and the cool sunk grey,
 *  outlines are the hairline, and the "primary" a component reaches for is the
 *  mode's button colour (ink by day, gold by night). */
private fun grilleScheme(p: DvPalette): androidx.compose.material3.ColorScheme {
    val t = grilleTokens(p.isNight)
    val base = if (p.isNight) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p.action, onPrimary = p.onAction,
        primaryContainer = t.sunk, onPrimaryContainer = p.ink,
        inversePrimary = p.reward,
        secondary = p.reward, onSecondary = p.onReward,
        secondaryContainer = t.sunk, onSecondaryContainer = p.ink,
        tertiary = p.ink, onTertiary = p.ground,
        tertiaryContainer = t.sunk, onTertiaryContainer = p.ink,
        background = p.ground, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink,
        surfaceVariant = t.sunk, onSurfaceVariant = p.inkSoft,
        surfaceTint = p.surface,
        inverseSurface = p.ink, inverseOnSurface = p.ground,
        outline = t.line, outlineVariant = t.line,
        scrim = t.scrim,
        surfaceBright = p.surface, surfaceDim = t.sunk,
        surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface,
        surfaceContainerHighest = t.sunk,
        // A plain red for "Delete", not the old terracotta record red.
        error = if (p.isNight) androidx.compose.ui.graphics.Color(0xFFF2B8B5) else androidx.compose.ui.graphics.Color(0xFFB3261E),
    )
}

/**
 * The palette is provided as [LocalDvPalette] and mapped into MaterialTheme, so
 * screens can use either. Prefer the palette for anything the grammar names
 * (reward, night zone, record); Material for generic surfaces and text.
 */
@Composable
fun DailyVoxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeId: ThemeId = ThemeId.GRILLE,
    content: @Composable () -> Unit,
) {
    val palette = paletteFor(themeId, darkTheme)
    CompositionLocalProvider(LocalDvPalette provides palette, LocalThemeId provides themeId) {
        MaterialTheme(
            colorScheme = palette.toScheme(grille = themeId == ThemeId.GRILLE),
            typography = DailyVoxTypography,
            content = content,
        )
    }
}
