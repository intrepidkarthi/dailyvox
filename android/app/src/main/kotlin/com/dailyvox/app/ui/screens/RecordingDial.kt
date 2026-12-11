package com.dailyvox.app.ui.screens

import com.dailyvox.app.R
import androidx.compose.ui.res.stringResource
import com.dailyvox.app.ui.theme.drawDialDecor
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.dailyvox.app.ui.theme.LocalDvPalette
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dailyvox.app.ui.components.drawGrille
import com.dailyvox.app.ui.components.MonoLabel
import kotlin.math.cos
import kotlin.math.sin

/**
 * B2b — the full-screen recording dial.
 *
 * Every number here is lifted from the design's own markup rather than
 * approximated: r=104 in a 230 box, 42 faint ticks under a gold elapsed arc, a
 * gold body orbiting at 12s and a pale one counter-orbiting at 22s, a 2.4s
 * breathing glow, 14 waveform bars on a staggered 1s scaleY loop, and a
 * 1.6s blink on the status line.
 *
 * ALWAYS NAVY, whatever the theme. Recording is a night moment by the spec's
 * own logic — the sky is always night — and it also means the dial reads the
 * same at 8am and 11pm.
 */
@Composable
fun RecordingDial(
    elapsed: Int,
    level: Float,
    partial: String,
    lastEntity: String?,
    /** True between Pause and Resume. The dial stays; the life goes out of it. */
    paused: Boolean,
    onStop: () -> Unit,
    onDiscard: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sky = LocalDvPalette.current.night
    // §8.8. The dial keeps every piece of information — ticks, arc, elapsed —
    // and stops orbiting, breathing and blinking. None of the meaning was in
    // the movement.
    val still = com.dailyvox.app.ui.components.reduceMotion()
    val t = rememberInfiniteTransition(label = "dial")

    // fsPulse — 2.4s, scale 1 -> 1.18, opacity .55 -> .15
    val glowRaw by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowRaw",
    )
    val glow = if (still) 0.5f else glowRaw
    // fsSpin — 12s forward, 22s reverse
    val orbitARaw by t.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitARaw",
    )
    val orbitA = if (still) 0f else orbitARaw
    val orbitBRaw by t.animateFloat(
        360f, 0f,
        infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitBRaw",
    )
    val orbitB = if (still) 180f else orbitBRaw
    // fsBlink — 1.6s on the status line, 2.4s on the entity chip
    val blinkRaw by t.animateFloat(
        1f, 0.35f,
        infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "blinkRaw",
    )
    val blink = if (still) 0.8f else blinkRaw
    val chipBlinkRaw by t.animateFloat(
        1f, 0.35f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "chipBlinkRaw",
    )
    val chipBlink = if (still) 0.8f else chipBlinkRaw

    Column(
        modifier
            .fillMaxSize()
            .background(sky.ground)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val grille = com.dailyvox.app.ui.components.isGrille()
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(if (paused) R.string.dial_status_paused else R.string.dial_status_recording)
                .let { if (grille) it.replace(" \u00B7 ", "   ") else it },
            fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 10.5.sp,
            letterSpacing = if (grille) 0.sp else 1.6.sp,
            fontWeight = FontWeight.SemiBold,
            // Paused holds steady. The blink means "live", so a paused dial that
            // kept pulsing would say the mic was still open.
            color = sky.reward.copy(alpha = if (paused) 0.55f else blink),
        )

        Spacer(Modifier.weight(1f))

        val themeId = com.dailyvox.app.ui.theme.LocalThemeId.current
        val dialPal = LocalDvPalette.current
        val dialDecor = com.dailyvox.app.ui.theme.decorated(themeId, dialPal)
        val ripple by com.dailyvox.app.ui.theme.decorPhase(4200)
        if (grille) GrilleDial(elapsed = elapsed, paused = paused)
        else Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(288.dp)) {
                val c = center
                val r = size.minDimension * 0.452f      // 104/230

                // The theme's dial: a die-cut ring, ripples, a bud, a rangoli.
                if (dialDecor) { drawDialDecor(themeId, dialPal, c, r, if (com.dailyvox.app.ui.theme.hasAnimatedDial(themeId)) ripple else 0f) }

                // A breathing flat disc behind everything (no blurred glow:
                // the product is flat). Sticker has its own ring instead.
                val gScale = 1f + 0.18f * glow
                if (!(dialDecor && themeId == com.dailyvox.app.ui.theme.ThemeId.STICKER)) drawCircle(
                    color = sky.reward.copy(alpha = 0.16f - 0.08f * glow),
                    radius = r * 0.92f * gScale, center = c,
                )

                // 42 faint ticks, and the gold ones that have been earned.
                val lit = elapsed.coerceAtMost(42)
                repeat(42) { i ->
                    val a = Math.toRadians(i * (360.0 / 42.0) - 90.0)
                    val p = Offset(
                        c.x + (r * cos(a)).toFloat(),
                        c.y + (r * sin(a)).toFloat(),
                    )
                    drawCircle(
                        color = if (i < lit) sky.reward else sky.ink.copy(alpha = 0.16f),
                        radius = if (i < lit) 3.dp.toPx() else 2.5.dp.toPx(),
                        center = p,
                    )
                }

                // The elapsed arc over the ticks. Past 42 seconds it keeps
                // sweeping rather than stopping — 42 is a shape, not a cutoff,
                // and a bar that freezes would read as "stop talking".
                if (elapsed > 0) {
                    drawArc(
                        color = sky.reward,
                        startAngle = -90f,
                        sweepAngle = 360f * ((elapsed % 42) / 42f),
                        useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r),
                        size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                        style = Stroke(5.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // Two orbiting bodies — the solar system, sped up while speaking.
                val aA = Math.toRadians(orbitA - 90.0)
                val pA = Offset(
                    c.x + ((r + 8.dp.toPx()) * cos(aA)).toFloat(),
                    c.y + ((r + 8.dp.toPx()) * sin(aA)).toFloat(),
                )
                drawCircle(sky.reward.copy(alpha = 0.4f), radius = 9.dp.toPx(), center = pA)
                drawCircle(sky.reward, radius = 5.dp.toPx(), center = pA)

                val aB = Math.toRadians(orbitB - 90.0)
                val rB = r - 22.dp.toPx()
                drawCircle(
                    sky.ink.copy(alpha = 0.8f),
                    radius = 3.dp.toPx(),
                    center = Offset(
                        c.x + (rB * cos(aB)).toFloat(),
                        c.y + (rB * sin(aB)).toFloat(),
                    ),
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "%d:%02d".format(elapsed / 60, elapsed % 60),
                    fontSize = 52.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay, 
                    color = sky.ink,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    stringResource(R.string.dial_ticks_lit, elapsed.coerceAtMost(42)),
                    fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 10.5.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = sky.ink.copy(alpha = 0.55f),
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Waveform(level = level, transition = t)

        Spacer(Modifier.height(18.dp))
        Text(
            when {
                paused -> stringResource(R.string.dial_paused)
                partial.isBlank() -> stringResource(R.string.dial_listening)
                else -> stringResource(R.string.dial_partial, partial)
            },
            fontSize = 12.5.sp, lineHeight = 19.sp,
            color = sky.ink.copy(alpha = 0.75f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        // "SARAH ✦ FILED TO YOUR SKY" — the moment the graph catches a name.
        if (lastEntity != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.dial_filed, com.dailyvox.app.system.LocaleFormat.upper(lastEntity)),
                fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
                color = sky.rewardText.copy(alpha = chipBlink),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(sky.reward.copy(alpha = 0.16f))
                    .border(1.dp, sky.reward.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            Modifier.fillMaxWidth().padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.Center,
            // Top-aligned: the discs are 48/76/48, so centring them left the
            // three captions on three different baselines.
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.height(96.dp), contentAlignment = Alignment.BottomCenter) {
                DialAction(stringResource(R.string.dial_discard), onDiscard) {
                    Text("✕", fontSize = 15.sp, color = sky.ink.copy(alpha = 0.7f))
                }
            }
            Spacer(Modifier.width(20.dp))
            // Stop is 76dp and red — the only red in the product, and it means
            // RECORDING rather than failure.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.height(96.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                // Sticker's stop is a tomato sticker: white die-cut edge, hard shadow.
                val stickerStop = dialDecor && themeId == com.dailyvox.app.ui.theme.ThemeId.STICKER
                Box(
                    Modifier
                        .size(76.dp)
                        .then(if (stickerStop) Modifier.drawBehind {
                            drawCircle(Color.Black.copy(alpha = 0.55f), size.minDimension / 2f,
                                       center + Offset(3.dp.toPx(), 4.dp.toPx()))
                        } else Modifier)
                        .clip(CircleShape)
                        .background(LocalDvPalette.current.record)
                        .then(if (stickerStop) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                        .clickable(onClick = onStop),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(23.dp)
                            .clip(RoundedCornerShape(if (grille) 4.dp else 6.dp))
                            // Grille's disc is gold (now recording), so its stop
                            // square takes the near-black that reads on gold.
                            .background(if (grille) com.dailyvox.app.ui.theme.Grille.GoldInk else sky.ink),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.dial_stop_keep), fontSize = 10.sp,
                     fontWeight = FontWeight.ExtraBold, color = sky.ink)
            }
            Spacer(Modifier.width(20.dp))
            Box(Modifier.height(96.dp), contentAlignment = Alignment.BottomCenter) {
                // This was wired to `onStop` — the same handler as Stop & keep,
                // so the pause glyph ended the recording.
                DialAction(
                    stringResource(if (paused) R.string.dial_resume else R.string.dial_pause),
                    if (paused) onResume else onPause,
                ) {
                    if (paused) {
                        // A right-pointing triangle, drawn rather than typed:
                        // ▶ in a text run sits off-centre in its own box.
                        Canvas(Modifier.size(15.dp)) {
                            val p = androidx.compose.ui.graphics.Path().apply {
                                moveTo(size.width * 0.18f, 0f)
                                lineTo(size.width, size.height / 2f)
                                lineTo(size.width * 0.18f, size.height)
                                close()
                            }
                            drawPath(p, sky.ink.copy(alpha = 0.8f))
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(2) {
                                Box(Modifier.size(4.dp, 15.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(sky.ink.copy(alpha = 0.8f)))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialAction(label: String, onClick: () -> Unit, glyph: @Composable () -> Unit) {
    val sky = LocalDvPalette.current.night
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .border(1.5.dp, sky.ink.copy(alpha = 0.3f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { glyph() }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold,
             color = sky.ink.copy(alpha = 0.55f))
    }
}

/**
 * 14 bars on a staggered 1s scaleY loop (fsWave: .35 -> 1), modulated by the
 * live mic level so it responds to the voice rather than just animating.
 */
@Composable
private fun Waveform(level: Float, transition: InfiniteTransition) {
    val sky = LocalDvPalette.current.night
    val heights = listOf(12, 20, 15, 24, 13, 22, 16, 24, 14, 21, 17, 23, 19, 14)
    val tones = listOf(0, 1, 2, 1, 0, 2, 1, 1, 2, 0, 1, 2, 1, 0)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(26.dp),
    ) {
        heights.forEachIndexed { i, h ->
            val phase by transition.animateFloat(
                0.35f, 1f,
                infiniteRepeatable(
                    tween(1000, delayMillis = i * 120, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse,
                ),
                label = "wave$i",
            )
            val scale = phase * (0.55f + level * 0.65f)
            Box(
                Modifier
                    .width(4.dp)
                    .height((h * scale).dp.coerceAtLeast(3.dp))
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        when (tones[i]) {
                            0 -> sky.reward.copy(alpha = 0.6f)
                            1 -> sky.reward
                            else -> sky.ink.copy(alpha = 0.75f)
                        }
                    )
            )
        }
    }
}

/**
 * Grille's dial: the icon's whole grille, 7 rows of 4+2, one slot per second.
 * Each second of the entry lights the next slot gold, left to right and top
 * to bottom, so 42 seconds fills the mark. Past 42 it stays full: 42 is a
 * shape, not a cutoff. No orbit, no glow: the only motion is a slot lighting.
 */
@Composable
private fun GrilleDial(elapsed: Int, paused: Boolean) {
    val sky = LocalDvPalette.current.night
    val gold = com.dailyvox.app.ui.theme.Grille.Gold
    val off = if (sky.ground == com.dailyvox.app.ui.theme.Grille.NightBg) com.dailyvox.app.ui.theme.Grille.NightSlotOff
        else sky.ink.copy(alpha = 0.16f)
    val lit = elapsed.coerceAtMost(42)
    val description = stringResource(R.string.dial_ticks_lit, lit)
    Column(horizontalAlignment = Alignment.CenterHorizontally,
           modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Text(
            "%d:%02d".format(elapsed / 60, elapsed % 60),
            fontSize = 56.sp, lineHeight = 60.sp,
            fontWeight = FontWeight.Medium, fontFamily = com.dailyvox.app.ui.theme.RedditMono,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            color = sky.ink,
        )
        Text(
            "0:42",
            fontSize = 13.sp, fontFamily = com.dailyvox.app.ui.theme.RedditMono,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            color = sky.inkSoft,
        )
        Spacer(Modifier.height(28.dp))
        Canvas(Modifier.width(248.dp).aspectRatio(
            com.dailyvox.app.ui.components.GrilleGeometry.WIDTH / com.dailyvox.app.ui.components.GrilleGeometry.height(7, false))) {
            drawGrille(rows = 7, litColor = if (paused) gold.copy(alpha = 0.55f) else gold, offColor = off, lit = lit)
        }
    }
}
