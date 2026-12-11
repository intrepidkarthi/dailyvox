package com.dailyvox.app.ui.components

import com.dailyvox.app.ui.theme.link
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyvox.app.R
import com.dailyvox.app.system.MoodYear
import com.dailyvox.app.system.SelfLabels
import com.dailyvox.app.ui.theme.MoodColors

/** A mood's fixed colour. Never the theme's: a day means the same in every palette. */
fun moodToneColor(tone: MoodYear.Tone): Color = when (tone) {
    MoodYear.Tone.BRIGHT -> MoodColors.Bright
    MoodYear.Tone.WARM -> MoodColors.Warm
    MoodYear.Tone.COOL -> MoodColors.Cool
    MoodYear.Tone.LOW -> MoodColors.Low
    MoodYear.Tone.QUIET -> MoodColors.Unread
}

fun moodColor(mood: String): Color = moodToneColor(MoodYear.tone(mood))

/**
 * "How's today?" on Speak (1.5): the canon moods, one tap saves today's
 * check-in, another tap on a different mood replaces it, a tap on the chosen
 * one clears it. Optional, never required, never repeated as a nag.
 */
@Composable
fun MoodCheckInCard(current: String?, onPick: (String?) -> Unit, onYear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val selected = current?.let { SelfLabels.canonical(it) ?: it }
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (selected != null) stringResource(R.string.checkin_today_is, moodWord(selected))
                else stringResource(R.string.checkin_title),
                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            val yearDescription = stringResource(R.string.checkin_your_year_description)
            Text(
                stringResource(R.string.checkin_your_year) + " " + forwardGlyph(),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = com.dailyvox.app.ui.theme.LocalDvPalette.current.link,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onYear)
                    .semantics { role = Role.Button; contentDescription = yearDescription }
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 8.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
        Spacer(Modifier.height(8.dp))
        // Unchosen chips are a neutral wash of the ink, not a theme fill: the
        // mood dots are the colour here, and a blue or pink chip would hide them.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SelfLabels.CANON.forEach { (key, _) ->
                val on = key == selected
                val word = moodWord(key)
                val state = if (on) stringResource(R.string.mood_chip_state_chosen) else null
                val action = stringResource(if (on) R.string.mood_chip_action_clear else R.string.mood_chip_action_choose)
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) scheme.primary else scheme.onSurface.copy(alpha = 0.07f))
                        .clickable(onClickLabel = action, role = Role.Button) { onPick(if (on) null else key) }
                        .semantics(mergeDescendants = true) {
                            contentDescription = word
                            state?.let { stateDescription = it }
                        }
                        .defaultMinSize(minHeight = 44.dp)
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(10.dp).clip(CircleShape).background(moodColor(key))
                            .then(if (on) Modifier.border(1.5.dp, scheme.onPrimary, CircleShape) else Modifier)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(word, fontSize = 14.sp, color = if (on) scheme.onPrimary else scheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.checkin_note), fontSize = 12.sp, lineHeight = 17.sp,
             color = scheme.onSurfaceVariant)
    }
}
