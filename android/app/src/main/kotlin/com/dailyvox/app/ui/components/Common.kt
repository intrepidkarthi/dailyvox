package com.dailyvox.app.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyvox.app.ui.theme.*

/**
 * White card, soft warm shadow, 5% ink hairline in Light; tonal lift, no border,
 * in Dark. FINAL-SPEC §1 and iOS's DesignSystem card.
 *
 * The border used to be DayTextSecondary -- 60% ink -- which drew a dark ring
 * round every Journal and Insights card. A hairline is 5%, not 60%.
 *
 * The caller's modifier (usually `clickable`) goes AFTER the clip, so the ripple
 * has the card's corners rather than a square.
 */
@Composable
fun DvCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val pal = LocalDvPalette.current
    val dark = pal.isNight
    // Grille: square-ish (12), a 1dp hairline, no shadow in either mode.
    val grille = LocalThemeId.current == ThemeId.GRILLE
    val shape = RoundedCornerShape(if (grille) 12.dp else 22.dp)
    // Themes that outline their cards (Sticker, High contrast, the calm set)
    // draw their own line; Default keeps the 5% hairline in day, none at night.
    val border = pal.cardBorder?.let { Modifier.border(pal.cardBorderWidth, it, shape) }
        ?: if (dark) Modifier else Modifier.border(1.dp, pal.ink.copy(alpha = 0.05f), shape)
    // Sticker cards sit on a hard, flat offset shadow instead of a soft one.
    val hard = LocalThemeId.current == ThemeId.STICKER && decorated(ThemeId.STICKER, pal)
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (hard) Modifier.drawBehind {
                drawRoundRect(
                    if (dark) Color.Black.copy(alpha = 0.65f) else pal.ink.copy(alpha = 0.9f),
                    topLeft = androidx.compose.ui.geometry.Offset(3.dp.toPx(), 4.dp.toPx()),
                    size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
                )
            } else Modifier)
            .then(if (dark || hard || grille) Modifier else Modifier.shadow(
                elevation = 6.dp, shape = shape,
                ambientColor = pal.ink.copy(alpha = 0.10f), spotColor = pal.ink.copy(alpha = 0.10f),
            ))
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .then(border)
            .then(modifier)
            .padding(if (grille) 16.dp else 18.dp),
        content = content,
    )
}

/** Entity chip — the name the detector found, shown so the user can see what was filed. */
@Composable
fun Chip(text: String, tint: Color = MaterialTheme.colorScheme.secondary) {
    Text(
        text,
        fontSize = 12.sp,
        color = tint,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** Valence dot. Gold above +0.3, sage above 0, cool blue above -0.3, else coral —
 *  fixed in every theme ([MoodColors]), never taken from the palette —
 *  the same four thresholds the iOS constellation uses, so a star and its entry
 *  can never disagree about mood. */
@Composable
fun ValenceDot(valence: Float?, size: Int = 8) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(valenceColor(valence))
    )
}

fun valenceColor(v: Float?): Color = when {
    // Unread (another language, or no scored word): a quiet grey, never a mood.
    v == null -> MoodColors.Unread
    v > 0.3f -> MoodColors.Bright
    v > 0f -> MoodColors.Warm
    v > -0.3f -> MoodColors.Cool
    else -> MoodColors.Low
}

/** Uppercase mono label — the design's DM Mono data-label role. */
@Composable
fun MonoLabel(text: String, modifier: Modifier = Modifier) {
    // Grille: data in Reddit Mono as written -- no tracked capitals, no eyebrow.
    val grille = LocalThemeId.current == ThemeId.GRILLE
    Text(
        // The reader's capitals, not Locale.ROOT's (B-13). Same for English.
        if (grille) text else com.dailyvox.app.system.LocaleFormat.upper(text),
        fontFamily = RedditMono,
        fontSize = if (grille) 11.5.sp else 10.5.sp,
        letterSpacing = if (grille) 0.sp else 1.2.sp,
        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
fun ScreenTitle(
    text: String,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Inline, next to the title. The earlier version floated a pill over
            // the bottom of the screen, which on a scrolling settings page sat
            // directly on top of "Export as PDF" -- a back control that hides a
            // real one is worse than no chrome at all.
            if (onBack != null) {
                Text(
                    backGlyph(), fontSize = 30.sp, style = androidx.compose.material3.LocalTextStyle.current.merge(Directional.GlyphStyle),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onBack)
                        .defaultMinSize(48.dp, 48.dp)
                        .wrapContentSize(),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(text, fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay, fontSize = 30.sp,
                 fontWeight = if (isGrille()) FontWeight.SemiBold else FontWeight.ExtraBold,
                 letterSpacing = if (isGrille()) (-0.6).sp else 0.sp,
                 color = MaterialTheme.colorScheme.onBackground)
            // Grille: the 4+2 row beside the title is the "you are here" mark.
            if (isGrille()) {
                Spacer(Modifier.width(12.dp))
                GrilleRow(width = 26.dp)
            }
        }
        trailing?.invoke()
    }
    // Grille: a hairline under every screen header.
    if (isGrille()) {
        Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(1.dp).background(currentGrilleTokens().line))
    }
    }
}

/**
 * Empty state. There is one rule here and the whole product's tone rests on it:
 * NO GUILT. A journal that greets a missed night with "you broke your streak"
 * teaches people to avoid opening it, which is precisely the retention failure
 * this app already measures. Every string below states the absence and offers
 * the next action, and none of them scold.
 */
@Composable
fun EmptyState(
    headline: String,
    body: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The hollow star: the same mark the widget uses for a night not yet
        // spoken, so absence looks identical everywhere in the product.
        val hollow = LocalDvPalette.current.reward
        androidx.compose.foundation.Canvas(Modifier.size(46.dp)) {
            val r = size.minDimension / 2f
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(center.x, center.y - r)
                cubicTo(center.x + r * .1f, center.y - r * .35f, center.x + r * .35f, center.y - r * .1f, center.x + r, center.y)
                cubicTo(center.x + r * .35f, center.y + r * .1f, center.x + r * .1f, center.y + r * .35f, center.x, center.y + r)
                cubicTo(center.x - r * .1f, center.y + r * .35f, center.x - r * .35f, center.y + r * .1f, center.x - r, center.y)
                cubicTo(center.x - r * .35f, center.y - r * .1f, center.x - r * .1f, center.y - r * .35f, center.x, center.y - r)
                close()
            }
            drawPath(path, hollow.copy(alpha = 0.4f),
                     style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))
        }
        Spacer(Modifier.height(18.dp))
        Text(headline, style = MaterialTheme.typography.titleMedium,
             color = MaterialTheme.colorScheme.onBackground,
             textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, fontSize = 14.sp, lineHeight = 21.sp,
             color = MaterialTheme.colorScheme.onSurfaceVariant,
             textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Text(
                action,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 24.dp, vertical = 13.dp),
            )
        }
    }
}
