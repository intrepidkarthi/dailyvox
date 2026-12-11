package com.dailyvox.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyvox.app.R
import com.dailyvox.app.data.Entry
import com.dailyvox.app.data.MoodCheckIn
import com.dailyvox.app.system.MoodYear
import com.dailyvox.app.ui.components.MonoLabel
import com.dailyvox.app.ui.components.backGlyph
import com.dailyvox.app.ui.components.moodColor
import com.dailyvox.app.ui.components.moodToneColor
import com.dailyvox.app.ui.components.moodWord
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/**
 * "Your year" (1.5): one cell per day, coloured by the mood the person chose
 * that day ([MoodYear.dayMoods]): a check-in, else the mood they picked on an
 * entry. Never a suggestion, never a reading of the words. Swipe for earlier
 * years; tap a day for its check-in and entries.
 *
 * [entries] must already be readable ([com.dailyvox.app.system.Sealed]): a
 * sealed entry neither colours a day nor appears under it.
 */
@Composable
fun YearScreen(
    entries: List<Entry>,
    checkIns: List<MoodCheckIn>,
    onOpenEntry: (Entry) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val moods = remember(entries, checkIns) { MoodYear.dayMoods(checkIns, entries, zone) }
    val years = remember(moods, entries, today) { MoodYear.years(moods, entries, today, zone).toList() }
    val pager = rememberPagerState(initialPage = years.lastIndex) { years.size }
    // The journal arrives after the first frame: when earlier years appear,
    // stay on this year rather than on whichever year is now at the old index.
    LaunchedEffect(years.first()) { pager.scrollToPage(years.lastIndex) }
    var selectedEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = selectedEpochDay?.let { LocalDate.ofEpochDay(it) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val backDescription = stringResource(R.string.year_back_description)
            Text(backGlyph(), fontSize = 30.sp,
                 style = LocalTextStyle.current.merge(com.dailyvox.app.ui.components.Directional.GlyphStyle),
                 color = scheme.onBackground,
                 modifier = Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onBack)
                     .semantics { contentDescription = backDescription; role = Role.Button }
                     .defaultMinSize(48.dp, 48.dp).wrapContentSize())
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.year_title), fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay,
                 fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = scheme.onBackground,
                 modifier = Modifier.semantics { heading() })
            com.dailyvox.app.ui.components.GrilleTitleMark()
        }
        com.dailyvox.app.ui.components.GrilleHeaderRule(Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        Text(
            stringResource(R.string.year_explainer),
            fontSize = 13.sp, lineHeight = 19.sp, color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
        )

        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { page ->
            YearGrid(
                year = years[page], today = today, moods = moods, selected = selected,
                onDay = { selectedEpochDay = it.toEpochDay() },
            )
        }
        if (years.size > 1) {
            Text(
                stringResource(R.string.year_swipe_hint),
                fontSize = 12.sp, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }

        Spacer(Modifier.height(12.dp))
        Legend()
        Spacer(Modifier.height(12.dp))
        DayPanel(selected, moods, checkIns, entries, zone, onOpenEntry)
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun YearGrid(
    year: Int,
    today: LocalDate,
    moods: Map<LocalDate, String>,
    selected: LocalDate?,
    onDay: (LocalDate) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val firstDay = com.dailyvox.app.system.Resurface.firstDayOfWeek(locale)
    // Three months a row on a phone, four on a wide screen.
    val perRow = if (LocalConfiguration.current.screenWidthDp >= 600) 4 else 3
    val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
    val blank = stringResource(R.string.year_day_blank)

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            String.format(locale, "%d", year),
            fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
            color = scheme.onBackground, modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp)
                .semantics { heading() },
        )
        (1..12).chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { m ->
                    val ym = YearMonth.of(year, m)
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        MonoLabel(ym.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale))
                        Spacer(Modifier.height(4.dp))
                        val lead = (ym.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
                        val cells = List(lead) { null } + (1..ym.lengthOfMonth()).map { ym.atDay(it) }
                        cells.chunked(7).forEach { week ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                (0 until 7).forEach { i ->
                                    val day = week.getOrNull(i)
                                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                                        if (day != null) DayCell(
                                            day = day, mood = moods[day], future = day.isAfter(today),
                                            isToday = day == today, isSelected = day == selected,
                                            description = moods[day]?.let { "${dateFmt.format(day)}, ${moodWord(it)}" }
                                                ?: String.format(locale, blank, dateFmt.format(day)),
                                            onClick = { onDay(day) },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                }
                // Keep the last row's months the same width as the others.
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    mood: String?,
    future: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(3.dp)
    val fill = when {
        mood != null -> moodColor(mood)
        // Neutral, never tinted: a blank day must not read as a mood colour
        // (Default's surfaceVariant is close to the sage of a calm day).
        future -> scheme.onSurface.copy(alpha = 0.035f)
        else -> scheme.onSurface.copy(alpha = 0.08f)
    }
    Box(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(fill)
            .then(
                when {
                    isSelected -> Modifier.border(2.dp, scheme.onBackground, shape)
                    isToday -> Modifier.border(1.5.dp, scheme.primary, shape)
                    else -> Modifier
                }
            )
            .clickable(enabled = !future, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = isSelected
            },
    )
}

/** The five fixed colours and the moods each stands for. */
@Composable
private fun Legend() {
    val scheme = MaterialTheme.colorScheme
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    val groups = remember {
        com.dailyvox.app.system.SelfLabels.CANON.map { it.first }.groupBy { MoodYear.tone(it) }
    }
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MoodYear.Tone.entries.forEach { tone ->
            val keys = groups[tone] ?: return@forEach
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(moodToneColor(tone)))
                Spacer(Modifier.width(6.dp))
                Text(keys.joinToString(", ") { moodWord(res, it) }, fontSize = 12.sp, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DayPanel(
    day: LocalDate?,
    moods: Map<LocalDate, String>,
    checkIns: List<MoodCheckIn>,
    entries: List<Entry>,
    zone: ZoneId,
    onOpenEntry: (Entry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .padding(horizontal = 17.dp, vertical = 15.dp),
    ) {
        if (day == null) {
            Text(stringResource(R.string.year_tap_a_day), fontSize = 14.sp, color = scheme.onSurfaceVariant)
            return@Column
        }
        Text(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(day),
            fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        val checkIn = checkIns.firstOrNull { MoodYear.dayOf(it) == day }
        val dayEntries = entries.filter { MoodYear.localDay(it.createdAt, zone) == day }.sortedBy { it.createdAt }
        if (checkIn == null && dayEntries.isEmpty()) {
            Text(stringResource(R.string.year_day_empty), fontSize = 14.sp, color = scheme.onSurfaceVariant)
            return@Column
        }
        checkIn?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(moodColor(it.mood)))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.year_day_checkin, moodWord(it.mood)), fontSize = 14.sp, color = scheme.onSurface)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (dayEntries.isNotEmpty()) {
            MonoLabel(pluralStringResource(R.plurals.year_day_entries, dayEntries.size, dayEntries.size))
            Spacer(Modifier.height(4.dp))
            val time = com.dailyvox.app.system.LocaleFormat.dateFormat("h:mm a", "jmm")
            dayEntries.forEach { e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenEntry(e) }
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape)
                        .background(e.selfLabel?.let { moodColor(it) } ?: scheme.surfaceVariant))
                    Spacer(Modifier.width(10.dp))
                    Text(time.format(java.util.Date(e.createdAt)), fontSize = 12.sp, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (e.isUntranscribed) stringResource(R.string.journal_card_untranscribed) else e.text,
                        fontSize = 14.sp, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
