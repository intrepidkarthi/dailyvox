package com.dailyvox.app.ui.components

import com.dailyvox.app.ui.theme.link
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyvox.app.R
import com.dailyvox.app.data.Entry
import com.dailyvox.app.system.Resurface
import com.dailyvox.app.system.Sealed
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Time capsule UI (1.5): the "Seal it" choice, the locked Journal card, the
 * open-early confirmation, the note after sealing and the opened capsule on
 * Today. Flat, theme-following, no emoji: the lock and the letter are drawn.
 */

/** A medium localized date, in the reader's own order (B-13). */
@Composable
fun capsuleDate(day: LocalDate): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(day)
}

@Composable
fun capsuleDate(opensOn: Long): String = capsuleDate(Sealed.openingDayOf(opensOn, ZoneId.systemDefault()))

/** A small padlock, drawn: body and shackle, in [color]. */
@Composable
fun LockGlyph(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = w * 0.12f
        drawArc(
            color = color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(w * 0.25f, h * 0.08f), size = Size(w * 0.5f, h * 0.56f),
            style = Stroke(stroke),
        )
        drawRoundRect(
            color = color, topLeft = Offset(w * 0.14f, h * 0.42f), size = Size(w * 0.72f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.12f),
        )
    }
}

/**
 * "Seal it until…": 1 month, 6 months, 1 year, or a picked date. [onSeal]
 * gets the stored opening moment ([Sealed.opensOn]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SealDialog(onSeal: (Long) -> Unit, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    var picking by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    if (picking) {
        // The picker speaks UTC midnights; a LocalDate goes in and out of it
        // through UTC so no time zone can move the chosen day.
        val earliest = Sealed.earliestPick(today)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = Sealed.openingDay(Sealed.Span.ONE_YEAR, today)
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(java.time.ZoneOffset.UTC)
                        .toLocalDate().isBefore(earliest)
                override fun isSelectableYear(year: Int): Boolean = year >= earliest.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.let { ms ->
                            val day = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                            if (Sealed.isValidPick(day, today)) onSeal(Sealed.opensOn(day, zone))
                        }
                    },
                ) { Text(stringResource(R.string.seal_date_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.seal_cancel)) }
            },
        ) { DatePicker(state = state) }
        return
    }

    SealSheet(today = today, zone = zone, onSeal = onSeal, onPick = { picking = true }, onDismiss = onDismiss)
}

/**
 * "Seal it" as a sheet, the comp's shape (g4): the note, four choices, and one
 * button that says exactly what will happen ("Seal until 11 Dec 2027"). A
 * choice is marked with a slot that fills gold when chosen -- gold means
 * chosen or sealed, nothing else -- and the button carries the gold bolt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SealSheet(
    today: LocalDate,
    zone: ZoneId,
    onSeal: (Long) -> Unit,
    onPick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pal = com.dailyvox.app.ui.theme.LocalDvPalette.current
    val tok = currentGrilleTokens()
    var chosen by remember { mutableStateOf(Sealed.Span.ONE_YEAR) }
    // Tapping Seal closes the letter and stamps it before the sheet goes, so
    // the seal is seen landing; reduced motion shows it sealed and goes.
    var sealing by remember { mutableStateOf(false) }
    val still = letterStill()
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = pal.ground,
        contentColor = pal.ink,
        scrimColor = tok.scrim,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 34.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp)).background(tok.line))
        },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            SealedLetter(
                state = if (sealing) LetterState.Sealed else LetterState.Open,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp, bottom = 10.dp).width(150.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.seal_action),
                     fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay, fontWeight = FontWeight.SemiBold,
                     fontSize = 24.sp, letterSpacing = (-0.4).sp, color = pal.ink,
                     modifier = Modifier.weight(1f).semantics { heading() })
                GrilleRow(width = 34.dp)
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.seal_body), fontSize = 14.sp, lineHeight = 20.sp, color = pal.inkSoft)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(tok.line))
            listOf(
                R.string.seal_one_month to Sealed.Span.ONE_MONTH,
                R.string.seal_six_months to Sealed.Span.SIX_MONTHS,
                R.string.seal_one_year to Sealed.Span.ONE_YEAR,
            ).forEach { (label, span) ->
                SealChoice(
                    label = stringResource(label),
                    until = capsuleDate(Sealed.openingDay(span, today)),
                    on = span == chosen,
                    onClick = { if (!sealing) chosen = span },
                )
            }
            SealChoice(stringResource(R.string.seal_pick_date), until = null, on = false,
                       onClick = { if (!sealing) onPick() })
            Spacer(Modifier.height(16.dp))
            val until = capsuleDate(Sealed.openingDay(chosen, today))
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.action)
                    .clickable {
                        if (sealing) return@clickable
                        val at = Sealed.opensOn(chosen, today, zone)
                        sealing = true
                        // Flap 450ms, stamp lands at +330ms, then ~600ms to see it.
                        scope.launch { delay(if (still) 350L else 1400L); onSeal(at) }
                    }
                    .semantics(mergeDescendants = true) { role = Role.Button },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The bolt: gold on the ink button by day; on the gold night
                // button it takes the button's ink so it stays visible.
                Box(Modifier.size(width = 6.dp, height = 14.dp).clip(RoundedCornerShape(1.dp))
                    .background(if (pal.action == tok.gold) pal.onAction else tok.gold))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.seal_until_button, until), fontSize = 16.sp,
                     fontWeight = FontWeight.SemiBold, color = pal.onAction)
            }
        }
    }
}

/** One choice: a slot (outlined, or gold when chosen), the label, and the
 *  opening date in mono on the chosen one. */
@Composable
private fun SealChoice(label: String, until: String?, on: Boolean, onClick: () -> Unit) {
    val pal = com.dailyvox.app.ui.theme.LocalDvPalette.current
    val tok = currentGrilleTokens()
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .semantics(mergeDescendants = true) {
                    role = if (until != null) Role.RadioButton else Role.Button
                    if (until != null) selected = on
                }
                .defaultMinSize(minHeight = 52.dp)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(width = 18.dp, height = 8.dp)) {
                val r = CornerRadius(this.size.height / 2f)
                if (on) drawRoundRect(tok.gold, cornerRadius = r)
                else drawRoundRect(tok.ink3, cornerRadius = r, style = Stroke(1.4.dp.toPx()))
            }
            Spacer(Modifier.width(14.dp))
            Text(label, fontSize = 16.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                 color = pal.ink, modifier = Modifier.weight(1f))
            if (on && until != null) {
                Text(until, fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 13.sp,
                     color = pal.inkSoft)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(tok.line))
    }
}

/** "Open it early?" Allowed, and asked once. */
@Composable
fun OpenEarlyDialog(opensOn: Long, onOpen: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.open_early_title)) },
        text = { Text(stringResource(R.string.open_early_body, capsuleDate(opensOn)), fontSize = 14.sp, lineHeight = 20.sp) },
        confirmButton = { TextButton(onClick = onOpen) { Text(stringResource(R.string.open_early_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.open_early_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

/**
 * The Journal's card for a sealed entry: when it was recorded and when it
 * opens, nothing else. No text, no mood, no audio, no preview, no length.
 */
@Composable
fun SealedCard(entry: Entry, onClick: () -> Unit) {
    val pal = com.dailyvox.app.ui.theme.LocalDvPalette.current
    val tok = currentGrilleTokens()
    val opens = capsuleDate(entry.opensOn ?: 0L)
    val recorded = capsuleDate(com.dailyvox.app.system.MoodYear.localDay(entry.createdAt, ZoneId.systemDefault()))
    val description = stringResource(R.string.sealed_card_description, recorded, opens)
    // "Sealed until %1$s", split so the date can be the headline (comp g4).
    // The words before the date stay the translator's, whatever their order;
    // a language that puts the date first keeps the whole line.
    val full = stringResource(R.string.sealed_until, opens)
    val at = full.indexOf(opens)
    val lead = if (at > 0 && at + opens.length == full.length) full.substring(0, at).trim() else null
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pal.surface)
            .border(1.dp, tok.line, shape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The capsule's mark: the letter, closed with the 42 wax seal.
        SealedLetter(LetterState.Sealed, Modifier.width(58.dp), compact = true)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            if (lead != null) {
                Text(lead, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = pal.inkSoft)
                Text(opens, fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay, fontSize = 22.sp,
                     fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, color = pal.ink, maxLines = 1)
            } else {
                Text(full, fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay, fontSize = 19.sp,
                     fontWeight = FontWeight.SemiBold, color = pal.ink)
            }
            Spacer(Modifier.height(5.dp))
            Text(stringResource(R.string.sealed_card_meta, recorded),
                 fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 12.sp, color = tok.goldText)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.sealed_card_hint), fontSize = 12.5.sp, lineHeight = 18.sp,
                 color = pal.inkSoft)
        }
    }
}

/** After a seal: when it opens, and that Today will bring it back. */
@Composable
fun JustSealedCard(opensOn: Long, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surface)
            .border(1.dp, currentGrilleTokens().line, RoundedCornerShape(12.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) {
                liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
            }) {
            GrilleMark(width = 30.dp, sealed = true)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.sealed_until, capsuleDate(opensOn)), fontSize = 15.sp,
                 fontWeight = FontWeight.Bold, color = scheme.onSurface)
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.just_sealed_body), fontSize = 13.sp, lineHeight = 19.sp,
             color = scheme.onSurfaceVariant)
        Text(
            stringResource(R.string.just_sealed_done),
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = com.dailyvox.app.ui.theme.LocalDvPalette.current.link,
            modifier = Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onDone)
                .semantics { role = Role.Button }
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = 14.dp)
                .wrapContentHeight(Alignment.CenterVertically),
        )
    }
}

/** An opened capsule on Today: "A message from you, recorded <date>", quoted. */
@Composable
fun CapsuleCard(opened: Resurface.Opened, goldText: Color, onOpen: (Entry) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(R.string.capsule_card_label, capsuleDate(opened.recorded))
    val body = opened.excerpt?.let { stringResource(R.string.past_quote, bidi(it)) }
        ?: stringResource(R.string.capsule_card_wordless)
    val description = stringResource(R.string.capsule_card_description, label, body)
    val tok = currentGrilleTokens()
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surface)
            .border(1.dp, tok.line, RoundedCornerShape(12.dp))
            .clickable { onOpen(opened.entry) }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        // The capsule has opened: the seal melts, the flap lifts, the note
        // rises (once each time the card appears).
        SealedLetter(
            LetterState.Opening,
            Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp).width(150.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                 color = if (isGrille()) tok.goldText else goldText)
        }
        Spacer(Modifier.height(8.dp))
        Text(body, fontSize = 15.sp, lineHeight = 22.sp,
             fontStyle = if (opened.excerpt != null) FontStyle.Italic else FontStyle.Normal,
             color = scheme.onSurface)
    }
}
