package com.dailyvox.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.dailyvox.app.BuildConfig
import com.dailyvox.app.ui.theme.Grille
import com.dailyvox.app.ui.theme.LocalDvPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The time capsule's mark (1.5): a soft letter closed with a gold wax seal
 * stamped with the icon's 42 (four notches left, two right, like the mic).
 *
 *  - [LetterState.Open]: flap up, no seal. The "Seal it" sheet before the tap.
 *  - [LetterState.Sealed]: flap down, seal on. Going Open -> Sealed plays the
 *    close and the stamp (with a light haptic as it lands).
 *  - [LetterState.Opening]: the opened capsule on Today. On appearance the seal
 *    melts, the flap opens and a note rises out; its end state is the open
 *    letter with the note standing in it.
 *
 * Drawn on a 150 x 120 unit board (the comp's viewBox), flat, no gradient.
 * Purely decorative: hidden from TalkBack, the surrounding card speaks.
 * Reduced motion and the store-screenshot build show the end state at once.
 */
enum class LetterState { Open, Sealed, Opening }

/** Where every moving part sits; the composable animates between these. */
internal data class LetterPose(
    /** Flap fold: 1 closed over the body, 0 edge-on, [FLAP_OPEN] standing up. */
    val flap: Float,
    /** Seal opacity before melting. */
    val seal: Float,
    /** 0 seal intact, 1 melted away. */
    val melt: Float,
    /** 0 note inside the envelope, 1 risen out. */
    val note: Float,
) {
    companion object {
        const val FLAP_OPEN = -0.55f

        fun end(state: LetterState): LetterPose = when (state) {
            LetterState.Open -> LetterPose(flap = FLAP_OPEN, seal = 0f, melt = 0f, note = 0f)
            LetterState.Sealed -> LetterPose(flap = 1f, seal = 1f, melt = 0f, note = 0f)
            LetterState.Opening -> LetterPose(flap = FLAP_OPEN, seal = 1f, melt = 1f, note = 1f)
        }

        /** Where an animated Opening starts: still sealed. */
        val sealed = end(LetterState.Sealed)
    }
}

/** Show end states without motion: the system's "remove animations", and the
 *  -PseedDemo debug build the Play Store frames are shot from. */
@Composable
fun letterStill(): Boolean = reduceMotion() || (BuildConfig.DEBUG && BuildConfig.SEED_DEMO_DATA)

@Composable
fun SealedLetter(
    state: LetterState,
    modifier: Modifier = Modifier,
    /** The Journal card's small letter: thinner stroke, bigger seal for its size,
     *  and the board cropped to the envelope (it never opens there). */
    compact: Boolean = false,
) {
    val still = letterStill()
    val view = LocalView.current
    val colors = letterColors()
    val start = remember {
        if (state == LetterState.Opening && !still) LetterPose.sealed else LetterPose.end(state)
    }
    val flap = remember { Animatable(start.flap) }
    val seal = remember { Animatable(start.seal) }
    val stamp = remember { Animatable(1f) }
    val melt = remember { Animatable(start.melt) }
    val note = remember { Animatable(start.note) }
    // Today's card usually sits below the fold: hold the opening until most of
    // the letter is actually on screen, or nobody would see it.
    var inView by remember { mutableStateOf(false) }

    LaunchedEffect(state, inView) {
        if (state == LetterState.Opening && !still && !inView) return@LaunchedEffect
        val end = LetterPose.end(state)
        val alreadyThere = flap.value == end.flap && seal.value == end.seal &&
            melt.value == end.melt && note.value == end.note
        if (alreadyThere) return@LaunchedEffect
        if (still || state == LetterState.Open) {
            if (state == LetterState.Sealed) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            flap.snapTo(end.flap); seal.snapTo(end.seal); melt.snapTo(end.melt); note.snapTo(end.note)
            stamp.snapTo(1f)
            return@LaunchedEffect
        }
        when (state) {
            LetterState.Sealed -> {
                // The flap folds down, then the wax comes down hard and settles.
                melt.snapTo(0f); note.snapTo(0f)
                flap.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
                stamp.snapTo(2.2f)
                coroutineScope {
                    launch { seal.animateTo(1f, tween(140)) }
                    launch {
                        stamp.animateTo(1f, keyframes {
                            durationMillis = 550
                            0.86f at 330 using FastOutSlowInEasing
                            1f at 550 using LinearOutSlowInEasing
                        })
                    }
                    launch {
                        delay(330)
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    }
                }
            }
            LetterState.Opening -> coroutineScope {
                launch { melt.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
                launch {
                    delay(650)
                    flap.animateTo(LetterPose.FLAP_OPEN, tween(600, easing = FastOutSlowInEasing))
                }
                launch {
                    delay(1100)
                    note.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
                }
            }
            LetterState.Open -> Unit
        }
    }

    val board = if (compact) CompactBoard else FullBoard
    val strokeDp = if (compact) 1.5.dp else 2.2.dp
    val sealR = if (compact) COMPACT_SEAL_R else SEAL_R
    val watch = if (state == LetterState.Opening && !still && !inView) {
        Modifier.onGloballyPositioned { c ->
            val shown = c.boundsInWindow().height
            if (c.size.height > 0 && shown >= c.size.height * 0.7f) inView = true
        }
    } else Modifier
    Canvas(modifier.aspectRatio(board.width / board.height).then(watch).clearAndSetSemantics {}) {
        val u = size.width / board.width
        translate(-board.left * u, -board.top * u) {
            scale(u, u, pivot = Offset.Zero) {
                drawLetter(
                    colors = colors,
                    stroke = strokeDp.toPx() / u,
                    flap = flap.value,
                    seal = seal.value,
                    stamp = stamp.value,
                    melt = melt.value,
                    note = note.value,
                    sealR = sealR,
                    meltDrop = 18.dp.toPx() / u,
                )
            }
        }
    }
}

// ── Geometry (units of the 150 x 120 board) ────────────────────────────────

private val FullBoard = Rect(0f, 0f, 150f, 120f)
/** The small letter only ever shows sealed: crop to the envelope. */
private val CompactBoard = Rect(10f, 25f, 140f, 113f)

private const val BODY_L = 15f
private const val BODY_T = 30f
private const val BODY_R = 135f
private const val BODY_B = 108f
private const val BODY_CORNER = 16f
private const val APEX_X = 75f
private const val APEX_Y = 84f
private const val SEAL_X = 75f
private const val SEAL_Y = 80f
private const val SEAL_R = 17f
/** 7.5dp on a ~58dp-wide letter. */
private const val COMPACT_SEAL_R = 19.5f

/** Top edges of the four left and two right notches (the middle two rows), at r17. */
private val notchLeft = floatArrayOf(71f, 76f, 81f, 86f)
private val notchRight = floatArrayOf(76f, 81f)
private const val NOTCH_LX = 63f
private const val NOTCH_RX = 78f
private const val NOTCH_W = 9f
private const val NOTCH_H = 3f

internal data class LetterColors(
    val body: Color,
    val flap: Color,
    val stroke: Color,
    val seal: Color,
    val rim: Color,
    val notch: Color,
    val note: Color,
    val noteLine: Color,
)

private val Cream = Color(0xFFFFF8EA)
private val WaxNotch = Color(0xFF5A3F08)

/** Grille uses the brand's letter colours; every other theme takes its own
 *  gold (reward) and surface, so a seal in Sticker or Winter is that theme's. */
@Composable
private fun letterColors(): LetterColors {
    val pal = LocalDvPalette.current
    val tok = currentGrilleTokens()
    if (isGrille()) {
        return LetterColors(
            body = if (pal.isNight) Grille.NightRaise else Color.White,
            flap = if (pal.isNight) Color(0xFF1A2234) else Cream,
            stroke = Grille.Gold, seal = Grille.Gold, rim = Grille.DayGoldText, notch = WaxNotch,
            note = Cream, noteLine = Grille.Gold,
        )
    }
    val gold = tok.gold
    val bright = gold.luminance() > 0.3f
    return LetterColors(
        body = pal.surface,
        flap = gold.copy(alpha = 0.12f).compositeOverSafe(pal.surface),
        stroke = gold,
        seal = gold,
        rim = if (bright) lerp(gold, Color.Black, 0.4f) else lerp(gold, Color.White, 0.45f),
        notch = if (bright) lerp(gold, Color.Black, 0.62f) else lerp(gold, Color.White, 0.7f),
        note = if (pal.isNight) lerp(pal.surface, Color.White, 0.9f) else Cream,
        noteLine = gold,
    )
}

private fun Color.compositeOverSafe(under: Color): Color {
    val a = alpha
    return Color(
        red = red * a + under.red * (1 - a),
        green = green * a + under.green * (1 - a),
        blue = blue * a + under.blue * (1 - a),
        alpha = 1f,
    )
}

/** The flap folded about the body's top edge by [fold]: 1 lies down over the
 *  body, negative stands up behind it. */
private fun flapPath(fold: Float): Path {
    fun y(v: Float) = BODY_T + (v - BODY_T) * fold
    // Standing up, the flap's foot tucks inside the body's rounded corners so
    // no lip shows past them (the body is drawn over it).
    if (fold < 0f) return Path().apply {
        moveTo(22f, 34f)
        lineTo(APEX_X, y(APEX_Y))
        lineTo(128f, 34f)
        close()
    }
    return Path().apply {
        moveTo(BODY_L, y(46f))
        quadraticTo(BODY_L, y(30f), 31f, y(30f))
        lineTo(119f, y(30f))
        quadraticTo(BODY_R, y(30f), BODY_R, y(46f))
        lineTo(APEX_X, y(APEX_Y))
        close()
    }
}

/** The envelope's front: the body below the V the side flaps make. */
private val frontPath = Path().apply {
    moveTo(BODY_L, 46f)
    lineTo(APEX_X, APEX_Y)
    lineTo(BODY_R, 46f)
    lineTo(BODY_R, BODY_B - BODY_CORNER)
    quadraticTo(BODY_R, BODY_B, BODY_R - BODY_CORNER, BODY_B)
    lineTo(BODY_L + BODY_CORNER, BODY_B)
    quadraticTo(BODY_L, BODY_B, BODY_L, BODY_B - BODY_CORNER)
    close()
}

private fun DrawScope.drawLetter(
    colors: LetterColors,
    stroke: Float,
    flap: Float,
    seal: Float,
    stamp: Float,
    melt: Float,
    note: Float,
    sealR: Float,
    meltDrop: Float,
) {
    val line = Stroke(width = stroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
    val bodyTopLeft = Offset(BODY_L, BODY_T)
    val bodySize = Size(BODY_R - BODY_L, BODY_B - BODY_T)
    val corner = CornerRadius(BODY_CORNER)

    // A standing flap is behind everything.
    if (flap < 0f) {
        val p = flapPath(flap)
        drawPath(p, colors.flap)
        drawPath(p, colors.stroke, style = line)
    }
    // The inside of the envelope.
    drawRoundRect(colors.body, bodyTopLeft, bodySize, corner)
    drawRoundRect(colors.stroke, bodyTopLeft, bodySize, corner, style = line)

    // The note, only once it is out of the sealed envelope.
    if (note > 0f || melt > 0f) {
        val top = 48f + (14f - 48f) * note
        val left = 41f
        val w = 68f
        drawRoundRect(colors.note, Offset(left, top), Size(w, 56f), CornerRadius(6f))
        drawRoundRect(colors.stroke, Offset(left, top), Size(w, 56f), CornerRadius(6f),
            style = Stroke(stroke * 0.6f))
        for (i in 0 until 3) {
            val ly = top + 12f + i * 9f
            val lw = if (i == 2) 30f else 46f
            drawLine(colors.noteLine, Offset(left + 11f, ly), Offset(left + 11f + lw, ly),
                strokeWidth = stroke * 0.9f, cap = StrokeCap.Round)
        }
    }

    // The front pocket over the note.
    drawPath(frontPath, colors.body)
    drawPath(frontPath, colors.stroke, style = line)

    // A lying flap is on top.
    if (flap >= 0f) {
        val p = flapPath(flap)
        drawPath(p, colors.flap)
        drawPath(p, colors.stroke, style = line)
    }

    // The wax seal.
    val alpha = (seal * (1f - melt)).coerceIn(0f, 1f)
    if (alpha > 0f) {
        val k = sealR / SEAL_R
        val cy = SEAL_Y + melt * meltDrop
        withTransform({
            translate(0f, cy - SEAL_Y)
            scale(scaleX = stamp, scaleY = stamp * (1f - 0.7f * melt), pivot = Offset(SEAL_X, SEAL_Y))
            scale(k, k, pivot = Offset(SEAL_X, SEAL_Y))
        }) {
            drawCircle(colors.seal, SEAL_R, Offset(SEAL_X, SEAL_Y), alpha = alpha)
            drawCircle(
                colors.rim, SEAL_R - 2.6f, Offset(SEAL_X, SEAL_Y), alpha = alpha,
                style = Stroke(width = 1.1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.4f, 2f))),
            )
            val nr = CornerRadius(NOTCH_H / 2f)
            for (y in notchLeft) drawRoundRect(colors.notch, Offset(NOTCH_LX, y),
                Size(NOTCH_W, NOTCH_H), nr, alpha = alpha)
            for (y in notchRight) drawRoundRect(colors.notch, Offset(NOTCH_RX, y),
                Size(NOTCH_W, NOTCH_H), nr, alpha = alpha)
        }
    }
}
