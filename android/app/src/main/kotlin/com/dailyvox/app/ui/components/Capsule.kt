package com.dailyvox.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
 * Today. Flat, theme-following, no emoji: the lock is drawn.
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.seal_title)) },
        text = {
            Column {
                Text(stringResource(R.string.seal_body), fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(14.dp))
                listOf(
                    R.string.seal_one_month to Sealed.Span.ONE_MONTH,
                    R.string.seal_six_months to Sealed.Span.SIX_MONTHS,
                    R.string.seal_one_year to Sealed.Span.ONE_YEAR,
                ).forEach { (label, span) ->
                    val until = capsuleDate(Sealed.openingDay(span, today))
                    SealOption(stringResource(label), until) { onSeal(Sealed.opensOn(span, today, zone)) }
                    Spacer(Modifier.height(8.dp))
                }
                SealOption(stringResource(R.string.seal_pick_date), null) { picking = true }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.seal_cancel)) }
        },
        containerColor = scheme.surface,
    )
}

@Composable
private fun SealOption(label: String, until: String?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface,
             modifier = Modifier.weight(1f))
        until?.let { Text(it, fontSize = 13.sp, color = scheme.onSurfaceVariant) }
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
    val scheme = MaterialTheme.colorScheme
    val opens = capsuleDate(entry.opensOn ?: 0L)
    val recorded = capsuleDate(com.dailyvox.app.system.MoodYear.localDay(entry.createdAt, ZoneId.systemDefault()))
    val description = stringResource(R.string.sealed_card_description, recorded, opens)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surface)
            .border(1.dp, scheme.onSurfaceVariant.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(scheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) { LockGlyph(scheme.onSurfaceVariant, 16.dp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.sealed_until, opens), fontSize = 15.5.sp,
                 fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Spacer(Modifier.height(3.dp))
            MonoLabel(stringResource(R.string.sealed_card_meta, recorded))
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.sealed_card_hint), fontSize = 12.5.sp, lineHeight = 18.sp,
                 color = scheme.onSurfaceVariant)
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
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) {
                liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
            }) {
            LockGlyph(scheme.onSurface, 16.dp)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.sealed_until, capsuleDate(opensOn)), fontSize = 15.sp,
                 fontWeight = FontWeight.Bold, color = scheme.onSurface)
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.just_sealed_body), fontSize = 13.sp, lineHeight = 19.sp,
             color = scheme.onSurfaceVariant)
        Text(
            stringResource(R.string.just_sealed_done),
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.primary,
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
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .clickable { onOpen(opened.entry) }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text("✦ $label", fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = goldText)
        Spacer(Modifier.height(8.dp))
        Text(body, fontSize = 15.sp, lineHeight = 22.sp,
             fontStyle = if (opened.excerpt != null) FontStyle.Italic else FontStyle.Normal,
             color = scheme.onSurface)
    }
}
