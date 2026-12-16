package com.dailyvox.app.ui.screens

import com.dailyvox.app.ui.theme.drawHeaderDecorAt
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyvox.app.ui.theme.DvPalette
import com.dailyvox.app.ui.theme.LocalDvPalette
import com.dailyvox.app.ui.theme.MoodColors
import com.dailyvox.app.ui.theme.FunnelDisplay
import com.dailyvox.app.ui.theme.ThemeGroup
import com.dailyvox.app.ui.theme.ThemeId
import com.dailyvox.app.ui.theme.paletteFor
import com.dailyvox.app.ui.theme.drawTile
import com.dailyvox.app.ui.theme.ThemeRelease
import com.dailyvox.app.R
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource

/** Sunset is the automatic mode: night from the real sunset, day from sunrise. */
@Composable
fun modeLabel(mode: ThemeChoice) = stringResource(when (mode) {
    ThemeChoice.LIGHT -> R.string.settings_theme_day
    ThemeChoice.DARK -> R.string.settings_theme_night
    ThemeChoice.SUNSET -> R.string.settings_theme_sunset
    ThemeChoice.SYSTEM -> R.string.settings_theme_system
})

/** The shipped themes' names. The unreleased twelve have none on purpose:
 *  nothing can show them (see [ThemeRelease]); their English label stands in. */
@StringRes
fun themeNameRes(id: ThemeId): Int? = when (id) {
    ThemeId.GRILLE -> R.string.theme_name_grille
    ThemeId.DEFAULT -> R.string.theme_name_default
    ThemeId.STICKER -> R.string.theme_name_sticker
    ThemeId.HIGH_CONTRAST -> R.string.theme_name_high_contrast
    ThemeId.MIST -> R.string.theme_name_mist
    ThemeId.PAPER_NOTEBOOK -> R.string.theme_name_paper_notebook
    ThemeId.WINTER -> R.string.theme_name_winter
    ThemeId.CHRISTMAS -> R.string.theme_name_christmas
    else -> null
}

@Composable
fun themeName(id: ThemeId): String = themeNameRes(id)?.let { stringResource(it) } ?: id.label

@Composable
private fun groupName(group: ThemeGroup): String = stringResource(when (group) {
    ThemeGroup.BOLD -> R.string.theme_group_bold
    ThemeGroup.CALM -> R.string.theme_group_calm
    ThemeGroup.SEASONS -> R.string.theme_group_seasons
    ThemeGroup.FESTIVALS -> R.string.theme_group_festivals
})

/** Three overlapping dots: the theme's page, its actor, its reward. */
@Composable
fun ThemeSwatch(id: ThemeId, size: Dp = 16.dp) {
    val p = paletteFor(id, dark = false)
    val ring = MaterialTheme.colorScheme.surface
    Row(horizontalArrangement = Arrangement.spacedBy(-(size / 3))) {
        listOf(p.ground, p.action, p.reward).forEach { c ->
            Box(
                Modifier.size(size).clip(CircleShape).background(c)
                    .border(1.5.dp, ring, CircleShape)
                    .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f), CircleShape)
            )
        }
    }
}

/**
 * Appearance: a live preview of Today, the Day / Night / Sunset mode, and the
 * released themes ([ThemeRelease]) in rows by group, scrolled sideways, so the choice never turns
 * Settings into a wall of colour. A tap applies at once; the whole app is the
 * second preview.
 */
@Composable
fun AppearanceScreen(
    themeId: ThemeId,
    onThemeId: (ThemeId) -> Unit,
    mode: ThemeChoice,
    onMode: (ThemeChoice) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val pal = LocalDvPalette.current
    val scroll = rememberScrollState()
    // Where each group's heading sits, so the screen can open on the chosen one.
    val groupTop = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<ThemeGroup, Int>() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Judged once per visit: a picker that reshuffled at midnight would move
    // the tile under the user's thumb.
    val today = androidx.compose.runtime.remember { ThemeRelease.today() }
    // The theme in use when the screen opened stays listed even out of season,
    // so tapping away from Christmas on 7 January does not make it vanish
    // mid-visit; it is gone the next time Appearance opens.
    val openedWith = androidx.compose.runtime.remember { themeId }
    val offered = ThemeRelease.available(today, themeId, openedWith)
    androidx.compose.runtime.LaunchedEffect(groupTop[themeId.group]) {
        val y = groupTop[themeId.group] ?: return@LaunchedEffect
        // Bold sits under the preview already; the rest scroll up just enough
        if (themeId.group != ThemeGroup.BOLD && scroll.value == 0) {
            scroll.scrollTo((y - with(density) { 220.dp.roundToPx() }).coerceAtLeast(0))
        }
    }
    val backLabel = stringResource(R.string.appearance_back)
    Column(modifier.fillMaxSize().verticalScroll(scroll)) {
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("‹", fontSize = 30.sp, color = scheme.onBackground,
                 modifier = Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onBack)
                     .semantics { contentDescription = backLabel }
                     .defaultMinSize(48.dp, 48.dp).wrapContentSize())
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.appearance_title), fontFamily = FunnelDisplay, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                 color = scheme.onBackground, modifier = Modifier.semantics { heading() })
        }

        Spacer(Modifier.height(10.dp))
        Crossfade(targetState = themeId to pal, animationSpec = tween(220), label = "preview") { (id, p) ->
            TodayPreview(id, p, Modifier.padding(horizontal = 24.dp))
        }

        Spacer(Modifier.height(14.dp))
        ModeControl(mode, onMode, Modifier.padding(horizontal = 24.dp))
        if (mode != ThemeChoice.LIGHT && !themeId.hasOwnDark) {
            Text(
                stringResource(R.string.appearance_day_only, themeName(themeId)),
                fontSize = 11.5.sp, lineHeight = 16.sp, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
            )
        }

        ThemeGroup.entries.forEach { group ->
            val ids = offered.filter { it.group == group }
            if (ids.isEmpty()) return@forEach
            Spacer(Modifier.height(14.dp))
            Text(groupName(group), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.onBackground,
                 modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() }
                     .onGloballyPositioned { groupTop[group] = it.positionInParent().y.toInt() })
            Spacer(Modifier.height(8.dp))
            // Open with the chosen tile in view, not off the edge of its row.
            val rowState = androidx.compose.foundation.lazy.rememberLazyListState(
                initialFirstVisibleItemIndex = (ids.indexOf(themeId) - 1).coerceAtLeast(0))
            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(ids, key = { it.key }) { id ->
                    ThemeTile(id, selected = id == themeId, onClick = { onThemeId(id) })
                }
            }
            if (ThemeId.CHRISTMAS in ids) {
                Text(stringResource(R.string.appearance_christmas_season), fontSize = 11.5.sp,
                     color = scheme.onSurfaceVariant,
                     modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun ModeControl(mode: ThemeChoice, onMode: (ThemeChoice) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val pal = LocalDvPalette.current
    val sunsetDescription = stringResource(R.string.appearance_mode_sunset_description)
    val systemDescription = stringResource(R.string.appearance_mode_system_description)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(pal.surface)
            .then(pal.cardBorder?.let { Modifier.border(pal.cardBorderWidth, it, RoundedCornerShape(16.dp)) } ?: Modifier)
            .padding(4.dp),
    ) {
        ThemeChoice.entries.forEach { choice ->
            val on = choice == mode
            val label = modeLabel(choice)
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (on) pal.onTabActive else scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (on) Modifier.background(pal.tabActive) else Modifier)
                    .clickable { onMode(choice) }
                    .semantics {
                        role = Role.RadioButton
                        selected = on
                        contentDescription = when (choice) {
                            ThemeChoice.SUNSET -> sunsetDescription
                            ThemeChoice.SYSTEM -> systemDescription
                            else -> label
                        }
                    }
                    .heightIn(min = 48.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
    }
}

/** A theme as a little page: its ground, a disc in its actor, a bar in its reward. */
@Composable
private fun ThemeTile(id: ThemeId, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val p = paletteFor(id, dark = false)
    val shape = RoundedCornerShape(16.dp)
    val name = themeName(id)
    val tileDescription = stringResource(R.string.appearance_theme_tile, name)
    Column(
        Modifier
            .width(92.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = tileDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(shape)
                .border(
                    if (selected) 2.5.dp else 1.dp,
                    if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.14f),
                    shape,
                ),
        ) {
            // the theme's signature, drawn small: band, weather, lamps, crescent
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                drawTile(id, p, density)
            }
            // The selected badge: page ink, ringed in the page ground, so it
            // stands off any tile (Christmas's green band and lights, Winter's
            // blue, High contrast's white) rather than matching it, as the
            // theme's own action colour did on Christmas.
            if (selected) Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp)
                    .clip(CircleShape).background(scheme.background)
                    .padding(2.5.dp)
                    .clip(CircleShape).background(scheme.onBackground),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = scheme.background)
            }
        }
        Text(
            name, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = scheme.onBackground, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp).heightIn(min = 30.dp),
        )
    }
}

/**
 * Today in miniature, drawn from the palette alone: header, an entry card, the
 * mood chip, the mic and the tab bar. The mood chip keeps its fixed mood colour.
 */
@Composable
private fun TodayPreview(id: ThemeId, p: DvPalette, modifier: Modifier) {
    val deco = com.dailyvox.app.ui.theme.decorated(id, p)
    val shape = RoundedCornerShape(22.dp)
    val previewDescription = stringResource(R.string.appearance_preview_description)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.ground)
            .border(1.dp, p.ink.copy(alpha = 0.10f), shape)
            .semantics(mergeDescendants = true) { contentDescription = previewDescription }
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        // The header carries the theme's band and motif, still (no weather here).
        val onBand = if (deco) p.onBand else null
        Row(
            Modifier.fillMaxWidth().then(
                if (deco) Modifier.drawBehind {
                    val area = androidx.compose.ui.geometry.Rect(-14.dp.toPx(), -11.dp.toPx(), size.width + 14.dp.toPx(), size.height + 8.dp.toPx())
                    drawHeaderDecorAt(id, p, area, 0.3f, density, dense = false)
                } else Modifier
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.speak_greeting_morning), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = onBand ?: p.ink)
                Text(androidx.compose.runtime.remember {
                    com.dailyvox.app.system.LocaleFormat.dateFormat("EEEE, MMMM d", "EEEEMMMMd").format(java.util.Date())
                }, fontSize = 10.5.sp, color = onBand?.copy(alpha = .82f) ?: p.inkSoft)
            }
            Text(androidx.compose.ui.res.pluralStringResource(R.plurals.streak_header, 33, 33), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = onBand ?: p.rewardText)
        }
        if (p.band != null && deco) Spacer(Modifier.height(6.dp))
        Spacer(Modifier.height(8.dp))
        val card = RoundedCornerShape(14.dp)
        Column(
            Modifier.fillMaxWidth()
                .then(if (deco && id == ThemeId.STICKER) Modifier.drawBehind {
                    drawRoundRect(p.ink.copy(alpha = .9f), topLeft = androidx.compose.ui.geometry.Offset(3.dp.toPx(), 3.dp.toPx()),
                                  size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()))
                } else Modifier)
                .clip(card).background(p.surface)
                .then(p.cardBorder?.let { Modifier.border(p.cardBorderWidth.coerceAtMost(1.5.dp), it, card) } ?: Modifier)
                .padding(10.dp),
        ) {
            Text(stringResource(R.string.appearance_preview_entry),
                 fontSize = 11.5.sp, lineHeight = 15.sp, color = p.ink, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.appearance_preview_mood), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                color = p.ink,
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .background(MoodColors.Warm.copy(alpha = 0.22f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(38.dp).clip(CircleShape).background(p.action),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(9.dp).height(15.dp).clip(RoundedCornerShape(5.dp)).background(p.onAction))
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface)
                .then(p.cardBorder?.let { Modifier.border(1.dp, it, RoundedCornerShape(14.dp)) } ?: Modifier)
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(R.string.nav_speak, R.string.nav_journal, R.string.nav_twin, R.string.nav_ask).map { stringResource(it) }.forEachIndexed { i, t ->
                Text(
                    t, fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
                    color = if (i == 0) p.onTabActive else p.inkSoft,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .then(if (i == 0) Modifier.background(p.tabActive) else Modifier)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}
