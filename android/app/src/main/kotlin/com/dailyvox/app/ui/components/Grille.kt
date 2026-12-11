package com.dailyvox.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dailyvox.app.ui.theme.GrilleTokens
import com.dailyvox.app.ui.theme.LocalDvPalette
import com.dailyvox.app.ui.theme.LocalThemeId
import com.dailyvox.app.ui.theme.ThemeId
import com.dailyvox.app.ui.theme.grilleTokens

/**
 * The grille: the app icon's mic slots, four on the left and two on the right
 * (the hidden 42), and every mark in the brand.
 *
 *  - Seven rows of 4+2 is 42 slots, one per second of a 42-second entry
 *    ([GrilleMark] with rows = 7).
 *  - One row is the divider and the active marker ([GrilleRow]).
 *  - Sealing slides one gold bolt down the gap between the four and the two,
 *    and the slots behind it dim to the line colour ([GrilleMark] sealed).
 *
 * Geometry is the comp's own (signal2/g4.html): a slot is 10 x 4 units with
 * round ends, columns at 0, 14, 28, 42 | 62, 76, rows every 8 units, the bolt 5
 * units wide at x = 54.5. Drawn, flat, no gradient and no blur, so it reads the
 * same in day and night.
 */
object GrilleGeometry {
    val columns = floatArrayOf(0f, 14f, 28f, 42f, 62f, 76f)
    const val WIDTH = 86f
    const val SLOT_W = 10f
    const val SLOT_H = 4f
    const val PITCH = 8f
    const val BOLT_X = 54.5f
    const val BOLT_W = 5f
    /** How far the bolt runs past the first and last row. */
    const val BOLT_OVER = 3f

    fun height(rows: Int, bolt: Boolean) = rows * PITCH - (PITCH - SLOT_H) + if (bolt) 2 * BOLT_OVER else 0f
}

/** The grille's colours for the screen in front of the user. Grille uses its
 *  own tokens; the other curated themes derive them from their palette so a
 *  sealed card still reads as sealed in Sticker or Winter. */
@Composable
@ReadOnlyComposable
fun currentGrilleTokens(): GrilleTokens {
    val p = LocalDvPalette.current
    if (LocalThemeId.current == ThemeId.GRILLE) return grilleTokens(p.isNight)
    return GrilleTokens(
        slot = p.ink, slotOff = p.ink.copy(alpha = 0.16f), line = p.cardBorder ?: p.ink.copy(alpha = 0.12f),
        ink3 = p.inkSoft, sunk = p.chip, gold = p.reward, goldText = p.rewardText,
        scrim = Color.Black.copy(alpha = 0.42f),
    )
}

/** True while the brand theme is the one on screen. */
@Composable
@ReadOnlyComposable
fun isGrille(): Boolean = LocalThemeId.current == ThemeId.GRILLE

/**
 * Draw [rows] rows of 4+2 slots into this scope's width.
 *
 * Slots are numbered row by row, left to right; the first [lit] take
 * [litColor] and the rest [offColor]. With [bolt] set the gold bolt is drawn
 * down the gap and the drawing starts [GrilleGeometry.BOLT_OVER] units lower
 * so the bolt has room above the first row.
 */
fun DrawScope.drawGrille(
    rows: Int,
    litColor: Color,
    offColor: Color,
    lit: Int = rows * 6,
    bolt: Color? = null,
) {
    val u = size.width / GrilleGeometry.WIDTH
    val top = if (bolt != null) GrilleGeometry.BOLT_OVER * u else 0f
    val slot = Size(GrilleGeometry.SLOT_W * u, GrilleGeometry.SLOT_H * u)
    val r = CornerRadius(GrilleGeometry.SLOT_H * u / 2f)
    for (row in 0 until rows) for (col in 0 until 6) {
        val i = row * 6 + col
        drawRoundRect(
            color = if (i < lit) litColor else offColor,
            topLeft = Offset(GrilleGeometry.columns[col] * u, top + row * GrilleGeometry.PITCH * u),
            size = slot, cornerRadius = r,
        )
    }
    if (bolt != null) {
        val h = GrilleGeometry.height(rows, bolt = true) * u
        drawRoundRect(
            color = bolt,
            topLeft = Offset(GrilleGeometry.BOLT_X * u, 0f),
            size = Size(GrilleGeometry.BOLT_W * u, h),
            cornerRadius = CornerRadius(1f * u),
        )
    }
}

/**
 * A grille mark at [width]. [lit] of the slots take [litColor] (default: the
 * slot ink), the rest the dimmed slot. [sealed] dims every slot and slides the
 * gold bolt down the gap: the time capsule's mark.
 */
@Composable
fun GrilleMark(
    width: Dp,
    modifier: Modifier = Modifier,
    rows: Int = 7,
    lit: Int = rows * 6,
    litColor: Color? = null,
    offColor: Color? = null,
    sealed: Boolean = false,
    tokens: GrilleTokens = currentGrilleTokens(),
) {
    val ratio = GrilleGeometry.WIDTH / GrilleGeometry.height(rows, sealed)
    Canvas(modifier.width(width).aspectRatio(ratio)) {
        drawGrille(
            rows = rows,
            litColor = if (sealed) tokens.slotOff else litColor ?: tokens.slot,
            offColor = offColor ?: tokens.slotOff,
            lit = if (sealed) 0 else lit,
            bolt = if (sealed) tokens.gold else null,
        )
    }
}

/** One 4+2 row: the divider and the "you are here" marker. */
@Composable
fun GrilleRow(width: Dp = 26.dp, modifier: Modifier = Modifier, color: Color? = null) {
    val t = currentGrilleTokens()
    GrilleMark(width, modifier, rows = 1, litColor = color ?: t.slot, tokens = t)
}

/**
 * A section divider: a 4+2 row at the start of a hairline. Under Grille only;
 * other themes keep their plain spacing, so this returns a spacer there.
 */
@Composable
fun GrilleDivider(modifier: Modifier = Modifier, markWidth: Dp = 26.dp) {
    if (!isGrille()) { Spacer(modifier.height(1.dp)); return }
    val t = currentGrilleTokens()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        GrilleMark(markWidth, rows = 1, tokens = t)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(t.line))
    }
}

/** Grille's mark beside a screen title: the 4+2 row, "you are here". */
@Composable
fun GrilleTitleMark() {
    if (!isGrille()) return
    Spacer(Modifier.width(12.dp))
    GrilleRow(width = 26.dp)
}

/** Grille's hairline under a screen header; nothing under other themes. */
@Composable
fun GrilleHeaderRule(modifier: Modifier = Modifier) {
    if (!isGrille()) return
    Box(modifier.fillMaxWidth().height(1.dp).background(currentGrilleTokens().line))
}
