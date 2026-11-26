package com.dailyvox.app.ui.screens

import com.dailyvox.app.ui.theme.drawSkyDecor
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.dailyvox.app.R
import com.dailyvox.app.data.Entry
import com.dailyvox.app.ui.components.valenceColor
import com.dailyvox.app.ui.theme.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.sin

/**
 * C2 — "Your sky".
 *
 * ALWAYS NAVY, in both themes (§8.4). Not a dark band on a cream screen: the
 * whole surface is night, including under the sky, because this is the one
 * screen the spec makes unconditional.
 *
 * This screen briefly followed the app theme instead. The reasoning was that a
 * navy screen among three cream ones read as a bug rather than as a mood, and
 * that note came back twice. It is reverted here because the spec states the
 * rule three times — §1 colour rules, §2.5, and acceptance criterion §8.4 —
 * and because the seam it was really describing was the cream NAV BAR sitting
 * under a navy sky, which the bar's `night` flag now fixes instead.
 *
 * The earlier build got the structure wrong in four ways worth naming, since
 * each was a decision rather than an oversight: it was titled "Your Twin" with
 * a resolution percentage badge, it drew straight lines between arbitrary
 * stars, it carried MIND/HEART/BODY stat cards, and everything below the sky
 * was cream. The design has none of that. It is a title, a star count, a sky
 * whose links CURVE out from the core, and one sentence about who you are.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TwinScreen(
    entries: List<Entry>,
    resolution: Int,
    onAsk: () -> Unit = {},
    onInsights: () -> Unit = {},
    onShare: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // §8.8. The sky still DRAWS everything under reduced motion — the
    // constellation is the content, not the animation — it just stops drifting,
    // twinkling and running a comet.
    val still = com.dailyvox.app.ui.components.reduceMotion()
    val sky = rememberInfiniteTransition(label = "sky")
    val orbitInnerRaw by sky.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(80_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitInnerRaw",
    )
    val orbitInner = if (still) 21f else orbitInnerRaw
    val orbitOuterRaw by sky.animateFloat(
        360f, 0f,
        infiniteRepeatable(tween(130_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitOuterRaw",
    )
    val orbitOuter = if (still) 88f else orbitOuterRaw
    val cometRaw by sky.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
        label = "cometRaw",
    )
    val comet = if (still) 140f else cometRaw
    val innerBodyRaw by sky.animateFloat(
        360f, 0f,
        infiniteRepeatable(tween(30_000, easing = LinearEasing), RepeatMode.Restart),
        label = "innerBody",
    )
    val innerBody = if (still) 200f else innerBodyRaw
    val coreGlowRaw by sky.animateFloat(
        0.7f, 1f,
        infiniteRepeatable(tween(5_000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "coreGlow",
    )
    val coreGlow = if (still) 0.5f else coreGlowRaw
    // Nine twinkle phases at the spec's 2.7-4.1s, each offset so no two land
    // together — that stagger is what stops it reading as a pulsing diagram.
    // Twinkles are the one loop that is purely decorative, so under reduced
    // motion they simply sit at full brightness.
    val twinkle = List(9) { i ->
        sky.animateFloat(
            1f, 0.22f,
            infiniteRepeatable(
                tween(2700 + i * 180, delayMillis = i * 260, easing = FastOutSlowInEasing),
                RepeatMode.Reverse,
            ),
            label = "tw$i",
        )
    }

    val named = remember(entries) { constellationNames(entries) }
    // Whether this phone's recogniser is capitalising names at all. The
    // constellation is built entirely from capitalised tokens, so a sky with no
    // names has two completely different causes and they need different words.
    val casing = remember(entries) {
        com.dailyvox.app.system.CasingCheck.of(entries.map { it.text })
    }
    // One star per named person at least, so every label has a star to sit
    // beside even when a single entry named three people.
    val starCount = maxOf(minOf(entries.size, 4), named.size)
    val depth = stringResource(when {
        entries.size >= 120 -> R.string.twin_depth_deep
        entries.size >= 60 -> R.string.twin_depth_forming
        entries.size >= 20 -> R.string.twin_depth_early
        else -> R.string.twin_depth_new
    })

    // Sized against what is BELOW it rather than as a fraction of the screen.
    // At 46% capped to 440dp, a 950dp phone showed the sky ending two thirds of
    // the way down with a band of empty navy under the cards — the one screen
    // where empty space reads as a failure to render rather than as room.
    // ~405dp is the header, summary card, link row, gaps and the nav pill,
    // measured on a 952dp screen rather than estimated. At 460 the sky stopped
    // two thirds down and left a band of empty navy; at 358 the link row sat
    // under the nav pill.
    val skyHeight = (androidx.compose.ui.platform.LocalConfiguration.current
        .screenHeightDp.dp - 405.dp).coerceIn(280.dp, 620.dp)

    // NIGHT TOKENS, UNDER BOTH THEMES (FINAL-SPEC §1 rules, §8.4). This screen
    // does not read `MaterialTheme.colorScheme` for anything it paints: the sky
    // is always night, so a day-theme variant of it is not a thing that exists.
    // Each theme brings its own night; the sky's grammar (gold core, blue
    // accent star) stays, with the theme's dial colour as its gold.
    val nz = LocalDvPalette.current.night
    val palette = SkyPalette(
        ink = nz.ink,
        line = nz.reward,
        core = nz.reward,
        accent = StarBlue,
    )
    val goldText = nz.rewardText

    Column(
        modifier
            .fillMaxSize()
            .background(nz.ground)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(stringResource(R.string.twin_title), fontFamily = Nunito, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                 color = nz.ink)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Star count, not a percentage. The number is what the user made.
                Text(
                    stringResource(R.string.twin_star_count, entries.size, depth),
                    fontFamily = Nunito, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp, color = goldText,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "↗", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = goldText,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onShare)
                        .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                        .wrapContentSize(),
                )
            }
        }

        // Grows into whatever the phone gives it. A fixed 300dp left a third of
        // a 952dp screen as empty navy under the cards.
        Box(
            Modifier
                .fillMaxWidth()
                .height(skyHeight)
                // §F: the sky is a share target in its own right, not only via
                // the header arrow. Long-press rather than tap, so exploring
                // the constellation never fires a share sheet by accident.
                .combinedClickable(onClick = {}, onLongClick = onShare)
        ) {
            val skyTheme = com.dailyvox.app.ui.theme.LocalThemeId.current
            val skyPal = com.dailyvox.app.ui.theme.LocalDvPalette.current
            val skyDecor = com.dailyvox.app.ui.theme.decorated(skyTheme, skyPal)
            val weather by com.dailyvox.app.ui.theme.decorPhase(14000)
            Canvas(Modifier.fillMaxSize()) {
                drawSky(
                    palette, entries, starCount, orbitInner, orbitOuter, comet, innerBody, coreGlow,
                    if (still) List(9) { 1f } else twinkle.map { it.value },
                )
                // The theme's sky: a Christmas star on the core, a crescent for
                // Eid and Ramadan, soft rain or snow for Monsoon and Winter.
                if (skyDecor) drawSkyDecor(skyTheme, skyPal, skyCore(size.width, size.height),
                    if (com.dailyvox.app.ui.theme.hasAnimatedSky(skyTheme)) weather else 0f)
            }
            // Named stars, labelled beside their OWN star. The labels used to
            // sit at three hard-coded box offsets while the stars were drawn at
            // four unrelated anchors, so a name and its star had no relationship
            // a reader could see. Both now read the same [skyAnchors].
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = constraints.maxWidth.toFloat()
                val h = constraints.maxHeight.toFloat()
                val anchors = skyAnchors(w, h)
                val core = skyCore(w, h)
                val tags = skyDecor && skyTheme == com.dailyvox.app.ui.theme.ThemeId.STICKER
                named.take(anchors.size).forEachIndexed { i, (n, _) ->
                    SkyName(
                        n, anchors[i], core, w, h,
                        // Quieter by rank, the way the stars thin out.
                        goldText.copy(alpha = 1f - i * 0.14f),
                        // Sticker: the names are little name-tag stickers.
                        tag = tags, tilt = if (i % 2 == 0) -4f else 3f,
                    )
                }
            }
        }

        // Why the sky has no names in it.
        //
        // Without this an empty constellation looks the same whether the user
        // has written about nobody or the recogniser has been discarding every
        // name they ever said -- and the second one is a fault in the app that
        // the app was unable to notice. See CasingCheck.
        CasingNote(casing, hasNames = named.isNotEmpty())

        // The one sentence. Everything the Twin has concluded, in a line, with
        // the count it rests on — so it can never sound more certain than it is.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(nz.surface)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(nz.reward),
                contentAlignment = Alignment.Center,
            ) {
                Text("✦", fontFamily = Nunito, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                     color = nz.onReward)   // ink on the gold disc, both themes
            }
            Text(
                summary(androidx.compose.ui.platform.LocalContext.current.resources, entries) ?: stringResource(
                    if (com.dailyvox.app.system.EarlySignals.shows(entries.size))
                        R.string.twin_still_listening_early
                    else R.string.twin_still_listening
                ),
                fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                color = nz.ink,
            )
        }

        // Week one: what can already be counted, until the patterns can speak.
        // Here because the Twin tab is where a new user goes looking.
        val zone = remember { java.time.ZoneId.systemDefault() }
        val early = remember(entries, zone) { com.dailyvox.app.system.EarlySignals.of(entries, zone) }
        if (early != null) {
            Spacer(Modifier.height(10.dp))
            com.dailyvox.app.ui.components.EarlySignalsCard(
                early, com.dailyvox.app.ui.components.EarlySignalsColors.night,
                Modifier.padding(horizontal = 16.dp),
            )
        }

        Spacer(Modifier.height(10.dp))
        // Insights is a SEGMENT of this tab (§3), not a fifth destination.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SkyLink(stringResource(R.string.twin_link_insights), stringResource(R.string.twin_link_insights_sub),
                    onInsights, Modifier.weight(1f))
            SkyLink(stringResource(R.string.twin_link_ask), stringResource(R.string.twin_link_ask_sub),
                    onAsk, Modifier.weight(1f))
        }
        Spacer(Modifier.height(120.dp))
    }
}

/**
 * The honest version of "no names yet".
 *
 * Deliberately different words for the two verdicts, because one of them is
 * ambiguous and the other is not:
 *
 *   - [Inconsistent] is unambiguous. Names ARE arriving capitalised sometimes,
 *     so the recogniser knows they are names -- and the detector's precision
 *     guard is then throwing them away for the whole journal. That is a real
 *     fault and it names the people being lost.
 *   - [NotCasing] is ambiguous and must not be stated as a fault. A journal
 *     that genuinely mentions nobody looks identical from the text alone, and
 *     telling that user their phone is broken would be the worse error.
 */
@Composable
private fun CasingNote(
    verdict: com.dailyvox.app.system.CasingCheck.Verdict,
    hasNames: Boolean,
) {
    val nz = LocalDvPalette.current.night
    val text = when (verdict) {
        is com.dailyvox.app.system.CasingCheck.Verdict.Inconsistent ->
            stringResource(
                R.string.twin_casing_inconsistent,
                verdict.contested.joinToString(", ") { it.replaceFirstChar(Char::uppercase) },
            )
        // Only worth saying when there is genuinely nothing in the sky. With
        // names already showing, the recogniser is plainly casing and this
        // verdict would just be wrong.
        com.dailyvox.app.system.CasingCheck.Verdict.NotCasing -> if (hasNames) null else
            stringResource(R.string.twin_casing_none)
        // Caseless (a journal mostly in Devanagari, Tamil...): no note. Casing
        // is not evidence about names in a script without capitals, and the
        // NotCasing copy above would blame the phone for the script.
        else -> null
    } ?: return

    Spacer(Modifier.height(14.dp))
    Text(
        text,
        fontSize = 13.5.sp, lineHeight = 20.sp,
        color = nz.inkSoft,
        modifier = Modifier.padding(horizontal = 26.dp),
    )
}

/** The one sentence, or null while there are too few entries to say it. */
private fun summary(res: android.content.res.Resources, entries: List<Entry>): String? {
    if (entries.size < 5) return null
    // Only entries the lexicon read. A journal it could not read (another
    // language) has no tone to name, and "measured" from a pile of unread
    // zeros would be a guess said as a finding.
    val read = entries.mapNotNull { com.dailyvox.app.system.ReadingLanguage.valence(it) }
    if (read.size < 5) return null
    val v = read.average()
    val tone = res.getString(when {
        v > 0.25 -> R.string.twin_tone_warm
        v > 0.05 -> R.string.twin_tone_even
        v > -0.15 -> R.string.twin_tone_measured
        else -> R.string.twin_tone_candid
    })
    val words = entries.sumOf { it.text.split(" ").size } / entries.size
    val length = res.getString(if (words > 40) R.string.twin_length_expansive else R.string.twin_length_economical)
    return res.getQuantityString(R.plurals.twin_summary, entries.size, tone, length, entries.size)
}

@Composable
private fun SkyLink(title: String, sub: String, onClick: () -> Unit, modifier: Modifier) {
    val nz = LocalDvPalette.current.night
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            // Night, like everything else on this screen. These two cards sit
            // directly under the sky; a cream pair below a navy constellation
            // is the seam that made the old always-night build look broken.
            .background(nz.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 14.dp),
    ) {
        Text(title, fontFamily = Nunito, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
             color = nz.ink)
        Spacer(Modifier.height(3.dp))
        Text(sub, fontSize = 12.5.sp, color = nz.inkSoft)
    }
}

/**
 * Every colour the sky draws with.
 *
 * All four are night tokens and none of them branch on the theme: "the sky is
 * always night" is a rule about this screen, not a preference. The struct stays
 * rather than inlining the constants because `drawSky` is a long function and
 * naming what each colour MEANS — ink, line, core, accent — is what keeps it
 * readable.
 */
private data class SkyPalette(
    /** Orbit rings and unnamed stars — the ink of the sky. */
    val ink: Color,
    /** Link strokes and the comet tail. Thin, so it needs contrast. */
    val line: Color,
    /** The core disc and comet head: the user, and a made thing, so gold. */
    val core: Color,
    val accent: Color,
)

/** Where the core sits: centred, a little above the middle. */
private fun skyCore(w: Float, h: Float) = Offset(w / 2f, h * 0.47f)

/**
 * The named-star positions, in the sky's own pixels. The ONE copy: the Canvas
 * draws stars here and the label layer places names from here, so the two
 * cannot drift apart again (iOS learned the same lesson in SkyView.labels).
 */
private fun skyAnchors(w: Float, h: Float): List<Offset> {
    val c = skyCore(w, h)
    return listOf(
        Offset(c.x - w * 0.23f, c.y - h * 0.21f),
        Offset(c.x + w * 0.24f, c.y - h * 0.16f),
        Offset(c.x - w * 0.17f, c.y + h * 0.28f),
        Offset(c.x + w * 0.22f, c.y + h * 0.23f),
    )
}

/**
 * One name, beside its star.
 *
 * Pushed outward along the core->star spoke so the text never sits on its node,
 * like iOS. The push is measured from the text's EDGE rather than its centre —
 * a fixed centre offset let long names run back over the star — and the result
 * is clamped inside the sky so a name near the rim is never cut off.
 */
@Composable
private fun SkyName(
    name: String, anchor: Offset, core: Offset, w: Float, h: Float, color: Color,
    tag: Boolean = false, tilt: Float = 0f,
) {
    Text(
        if (tag) name else com.dailyvox.app.system.LocaleFormat.upper(name),
        fontFamily = Nunito, fontSize = if (tag) 12.sp else 11.5.sp, fontWeight = FontWeight.Black,
        letterSpacing = if (tag) 0.sp else 0.6.sp, color = if (tag) Color(0xFF1D1F24) else color, maxLines = 1,
        modifier = Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val dx = anchor.x - core.x
            val dy = anchor.y - core.y
            val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val ux = dx / len
            val uy = dy / len
            val push = 12.dp.toPx() + abs(ux) * p.width / 2f + abs(uy) * p.height / 2f
            val margin = 8.dp.toPx()
            val x = (anchor.x + ux * push - p.width / 2f)
                .coerceIn(margin, (w - p.width - margin).coerceAtLeast(margin))
            val y = (anchor.y + uy * push - p.height / 2f)
                .coerceIn(margin, (h - p.height - margin).coerceAtLeast(margin))
            layout(p.width, p.height) { p.place(x.roundToInt(), y.roundToInt()) }
        }.then(if (tag) Modifier
            .rotate(tilt)
            .drawBehind {
                // a hard flat shadow, then the white tag with an ink edge
                val cr = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx())
                drawRoundRect(Color.Black.copy(alpha = 0.55f), topLeft = Offset(2.dp.toPx(), 3.dp.toPx()), size = size, cornerRadius = cr)
                drawRoundRect(Color.White, size = size, cornerRadius = cr)
                drawRoundRect(Color(0xFF1D1F24), size = size, cornerRadius = cr,
                              style = Stroke(1.5.dp.toPx()))
            }
            .padding(horizontal = 7.dp, vertical = 2.dp) else Modifier),
    )
}

/** Matches ConstellationView.maxDrawnStars on iOS, so both skies saturate at
 *  the same density. */
private const val MAX_DRAWN_TWINKLES = 156

/**
 * The sky itself. Links CURVE out of the core as quadratic beziers, which is
 * what makes it read as a constellation rather than a network diagram.
 */
private fun DrawScope.drawSky(
    palette: SkyPalette,
    entries: List<Entry>,
    starCount: Int,
    orbitInner: Float,
    orbitOuter: Float,
    comet: Float,
    innerBody: Float,
    coreGlow: Float,
    twinkle: List<Float>,
) {
    val core = skyCore(size.width, size.height)
    val cx = core.x
    val cy = core.y

    // Centre glow, breathing at 5s.
    drawCircle(
        brush = Brush.radialGradient(
            listOf(palette.core.copy(alpha = 0.22f * coreGlow), Color.Transparent),
            center = core, radius = size.minDimension * 0.62f,
        ),
        radius = size.minDimension * 0.62f, center = core,
    )

    // Two dashed orbit rings, counter-rotating. The dash PHASE carries the
    // rotation — spinning a circle is a no-op, so a rotation transform would
    // have produced a perfectly static ring.
    listOf(
        (size.minDimension * 0.20f) to orbitInner,
        (size.minDimension * 0.33f) to orbitOuter,
    ).forEach { (rad, rot) ->
        val circumference = (2.0 * Math.PI * rad).toFloat()
        drawCircle(
            color = palette.ink.copy(alpha = if (rad < size.minDimension * 0.25f) 0.16f else 0.10f),
            radius = rad, center = core,
            style = Stroke(
                1.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                    floatArrayOf(1.dp.toPx(), 6.dp.toPx()), circumference * (rot / 360f),
                ),
            ),
        )
    }

    // Named stars, each on a curved link out of the core.
    val anchors = skyAnchors(size.width, size.height)
    // Control points pushed PERPENDICULAR to each core->star line. Placing them
    // on the line (as the first version did) produces a mathematically valid
    // quadratic that is visually a straight segment — the curve has to bow.
    val controls = anchors.mapIndexed { i, p ->
        val mx = (core.x + p.x) / 2f
        val my = (core.y + p.y) / 2f
        val dx = p.x - core.x
        val dy = p.y - core.y
        val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        // Alternate the bow direction so the four links do not all sweep the
        // same way, which would read as a fan rather than a constellation.
        val bow = if (i % 2 == 0) 0.22f else -0.18f
        Offset(mx + (-dy / len) * len * bow, my + (dx / len) * len * bow)
    }
    repeat(starCount.coerceAtMost(anchors.size)) { i ->
        val p = anchors[i]
        drawPath(
            Path().apply {
                moveTo(core.x, core.y)
                quadraticBezierTo(controls[i].x, controls[i].y, p.x, p.y)
            },
            color = palette.line.copy(alpha = 0.5f - i * 0.06f),
            style = Stroke(1.4.dp.toPx()),
        )
        val c = if (i == 1) palette.accent else palette.ink
        drawCircle(c.copy(alpha = 0.15f), radius = (11 - i).dp.toPx(), center = p)
        drawCircle(
            if (i == 3) palette.core.copy(alpha = 0.85f) else c,
            radius = (6 - i * 0.5f).dp.toPx(), center = p,
        )
    }

    // The core: a soft disc under a solid one.
    drawCircle(palette.core.copy(alpha = 0.2f), radius = 18.dp.toPx() * coreGlow, center = core)
    drawCircle(palette.core, radius = 11.dp.toPx(), center = core)

    // Comet on the outer ring, with a tail.
    val rOuter = size.minDimension * 0.33f
    repeat(6) { k ->
        val a = Math.toRadians(comet - 90.0 - k * 2.6)
        drawCircle(
            palette.line.copy(alpha = 0.28f * (1f - k / 6f)),
            radius = (3.0f - k * 0.4f).coerceAtLeast(0.6f).dp.toPx(),
            center = Offset(
                cx + (rOuter * cos(a)).toFloat(),
                cy + (rOuter * sin(a)).toFloat(),
            ),
        )
    }
    val ca = Math.toRadians(comet - 90.0)
    val cp = Offset(cx + (rOuter * cos(ca)).toFloat(), cy + (rOuter * sin(ca)).toFloat())
    drawCircle(palette.core.copy(alpha = 0.25f), radius = 6.dp.toPx(), center = cp)
    drawCircle(palette.core, radius = 2.6.dp.toPx(), center = cp)

    // A blue body on the inner ring, the other way.
    val rInner = size.minDimension * 0.20f
    val ba = Math.toRadians(innerBody - 90.0)
    drawCircle(
        palette.accent, radius = 2.dp.toPx(),
        center = Offset(cx + (rInner * cos(ba)).toFloat(), cy + (rInner * sin(ba)).toFloat()),
    )

    // The rest of the journal as small twinkling stars, seeded off each entry so
    // the same sky is drawn every time.
    //
    // CAPPED. One twinkle per entry meant an 875-entry journal drew 871 circles
    // on every animation frame, and it got worse the longer someone used the
    // app — precisely backwards. Past a couple of hundred the additions are not
    // visible anyway: they land on top of each other in the same disc. The
    // COUNT stays honest; only the rendering is bounded. iOS caps at the same
    // number in ConstellationView.maxDrawnStars.
    entries.drop(4).take(MAX_DRAWN_TWINKLES).forEachIndexed { i, e ->
        var s = (e.createdAt xor (i * 7919L))
        fun rnd(): Float { s = s * 6364136223846793005L + 1442695040888963407L
                           return ((s ushr 33) % 10000) / 10000f }
        val p = Offset(rnd() * size.width, rnd() * size.height)
        // Keep the core legible.
        if (abs(p.x - cx) < size.width * 0.10f && abs(p.y - cy) < size.height * 0.12f) return@forEachIndexed
        val tw = if (twinkle.isEmpty()) 1f else twinkle[i % twinkle.size]
        drawCircle(
            valenceColor(e.valence).copy(alpha = 0.5f * tw),
            radius = (1.6f + (i % 3) * 0.35f).dp.toPx(),
            center = p,
        )
    }
}

/**
 * The constellation's named stars: the three people on the most entries,
 * from entries whose names the gate can read (B-5). A German entry saved
 * before 1.3 can still carry "Arbeit" as a person; in the Twin's sky that
 * would be a claim about a life.
 */
internal fun constellationNames(entries: List<com.dailyvox.app.data.Entry>): List<Pair<String, Int>> =
    entries.flatMap { com.dailyvox.app.system.ReadingLanguage.people(it) }
        .groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }
        .take(3).map { it.key to it.value }
