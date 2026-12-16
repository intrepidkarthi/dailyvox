@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.dailyvox.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.dailyvox.app.R

/**
 * Three faces, bundled -- never falling back to Roboto (Grille, Dec 2026).
 *
 *  - Funnel Display (500/600/700) for headings, tightened about -0.02em at
 *    large sizes.
 *  - Funnel Sans (400/500/600) for UI and body.
 *  - Reddit Mono (400/500), tabular, for data only: dates, times, durations.
 *
 * All three are OFL (licences in assets/licenses) and bundled rather than
 * downloaded, because a journal that works in airplane mode cannot have its
 * typography depend on a network fetch.
 *
 * Stable M3 Typography has no defaultFontFamily, so every style is written out:
 * the only way to give body and display different families.
 */
/* Each Font pins the variable font's `wght` axis: `Font(resId, weight)` alone
 * only tells the matcher which weight an entry serves and would render the
 * file's default instance (the thin-weight trap iOS fixed in DVFont.swift). */
/** Headings. 800/900 requests resolve to 700, the heaviest the brand uses. */
val FunnelDisplay = FontFamily(
    listOf(400, 500, 600, 700, 800, 900).map { w ->
        Font(R.font.funnel_display_variable, FontWeight(w),
             variationSettings = FontVariation.Settings(FontVariation.weight(w.coerceAtMost(700))))
    }
)

/** UI and body. 700+ requests resolve to 600. */
val FunnelSans = FontFamily(
    listOf(400, 500, 600, 700, 800, 900).map { w ->
        Font(R.font.funnel_sans_variable, FontWeight(w),
             variationSettings = FontVariation.Settings(FontVariation.weight(w.coerceAtMost(600))))
    }
)

/** Data only. Every weight resolves to 400 or 500. */
val RedditMono = FontFamily(
    listOf(300, 400, 500, 600, 700, 800, 900).map { w ->
        Font(R.font.reddit_mono_variable, FontWeight(w),
             variationSettings = FontVariation.Settings(FontVariation.weight(if (w <= 400) 400 else 500)))
    }
)

/** Tabular figures, so a running timecode does not jitter. */
val MonoFeatures = "tnum"

private val tight = (-0.02).em

val DailyVoxTypography = Typography(
    displayLarge = TextStyle(fontFamily = FunnelDisplay, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = tight),
    displayMedium = TextStyle(fontFamily = FunnelDisplay, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = tight),
    displaySmall = TextStyle(fontFamily = FunnelDisplay, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = tight),
    headlineLarge = TextStyle(fontFamily = FunnelDisplay, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = tight),
    headlineMedium = TextStyle(fontFamily = FunnelDisplay, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = tight),
    headlineSmall = TextStyle(fontFamily = FunnelDisplay, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = tight),
    titleLarge = TextStyle(fontFamily = FunnelDisplay, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.015).em),
    titleMedium = TextStyle(fontFamily = FunnelSans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FunnelSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FunnelSans, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FunnelSans, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = FunnelSans, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = FunnelSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = RedditMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, fontFeatureSettings = MonoFeatures),
    labelSmall = TextStyle(fontFamily = RedditMono, fontWeight = FontWeight.Medium, fontSize = 10.sp, fontFeatureSettings = MonoFeatures),
)
