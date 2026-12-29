package com.rideearn.re.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as L
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** One saved shift worth cheering. [badge] is set only for a target hit or a milestone. */
class Cheer(val gain: String, val badge: String?, val caption: String)

/** Where the gauge and the Save button are on screen. Plain fields: only the drawing below reads them. */
class Stage { var mid = Offset.Zero; var radius = 0f; var progress = 0f; var save = Offset.Zero }
val LocalStage = staticCompositionLocalOf { Stage() }

private class Coin(r: Random, i: Int, n: Int) {
    val start = i.toFloat() / n * .42f
    val bend = (r.nextFloat() - .5f) * 260f
    val lift = 60f + r.nextFloat() * 130f
    val spin = 2f + r.nextFloat() * 2f
}

private class Scrap(r: Random) {
    val angle = -PI / 2 + (r.nextDouble() - .5) * PI * 1.5
    val speed = .35f + r.nextFloat() * .75f
    val long = 7f + r.nextFloat() * 8f
    val turn = (r.nextFloat() - .5f) * 900f
    val flip = 3f + r.nextFloat() * 5f
    val sway = r.nextFloat() * 6f
    val tone = r.nextInt(5)
    val ribbon = r.nextFloat() < .7f
}

private const val COINS_MS = 1050
private const val RIDE_MS = 3000
internal const val RIDE_END = .44f // the share of the ride spent crossing the arc

/** Coins fly from Save into the gauge; a win adds a ride over the arc, a badge and confetti. Idle, it draws nothing. */
@Composable
fun Celebration(cheer: Cheer?) {
    if (!M.on) return
    val c = C; val stage = LocalStage.current
    val density = LocalDensity.current; val ime = WindowInsets.ime
    val haptic = LocalHapticFeedback.current; val haptics = LocalHaptics.current
    val coinsT = remember { Animatable(1f) }; val rideT = remember { Animatable(1f) }
    val seen = remember { arrayOf(cheer) }
    val text = rememberTextMeasurer()
    val rupee = remember { text.measure("₹", T.monoBold.copy(color = Black)) }
    val gain = remember(cheer, c) { cheer?.let { text.measure(it.gain, T.head.copy(color = c.onInk)) } }
    val badge = remember(cheer) { cheer?.badge?.let { text.measure(it, T.big.copy(color = Black, fontSize = T.big.fontSize * if (it.length > 5) .72f else 1f)) } }
    val caption = remember(cheer) { cheer?.let { text.measure(it.caption, T.label.copy(color = Black)) } }
    val coins = remember(cheer) { val r = Random.Default; val n = if (cheer?.badge != null) 14 else 8; List(n) { Coin(r, it, n) } }
    val scraps = remember(cheer) { List(if (cheer?.badge != null) 56 else 0) { Scrap(Random.Default) } }
    val sun = remember { MorphShape.sun() }; val spark = remember { MorphShape.spark() }
    val bike = painterResource(L.drawable.lucide_ic_motorbike)

    LaunchedEffect(cheer) {
        if (cheer == null || cheer === seen[0]) return@LaunchedEffect
        seen[0] = cheer
        // Let the keyboard finish first: the stage is still, and the two animations don't fight for frames.
        withTimeoutOrNull(600) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
        coinsT.snapTo(0f)
        launch { coinsT.animateTo(1f, tween(COINS_MS, easing = LinearEasing)) }
        if (cheer.badge != null) {
            rideT.snapTo(0f)
            launch {
                snapshotFlow { rideT.value > RIDE_END }.first { it }
                if (haptics) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            }
            rideT.animateTo(1f, tween(RIDE_MS, 450, LinearEasing))
        }
    }

    val tones = listOf(c.accent, c.ink, c.red, c.onMint, c.pink)
    Canvas(Modifier.fillMaxSize()) {
        if (stage.radius <= 0f) return@Canvas
        val ride = rideT.value; val pour = coinsT.value
        if (ride < 1f && ride > 0f) {
            trail(stage, ride, c.accent, spark, tones)
            rider(stage, ride) { size -> with(bike) { draw(size, colorFilter = ColorFilter.tint(c.ink)) } }
            finale(stage, ride, scraps, tones, c.accent, sun, badge, caption)
        }
        if (pour < 1f && cheer != null) pour(stage, pour, coins, c.accent, rupee, gain, c.ink)
    }
}

internal fun ease(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
internal fun out(t: Float) = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)
/** Overshoots slightly and settles, like the app's springs. */
internal fun pop(t: Float) = t.coerceIn(0f, 1f).let { 1f + 2.7f * (it - 1f).pow(3) + 1.7f * (it - 1f).pow(2) }
internal fun Stage.at(p: Float, extra: Float = 0f) = (PI * (1 + p)).let { Offset(mid.x + (radius + extra) * cos(it).toFloat(), mid.y + (radius + extra) * sin(it).toFloat()) }

private fun DrawScope.pour(s: Stage, t: Float, coins: List<Coin>, accent: Color, rupee: TextLayoutResult, gain: TextLayoutResult?, ink: Color) {
    val goal = s.at(s.progress)
    val r = 10.dp.toPx()
    coins.forEach { k ->
        val p = (t - k.start) / .5f
        if (p <= 0f) return@forEach
        if (p >= 1f) { // each landing rings the gauge
            val ring = (p - 1f) * 2.4f
            if (ring < 1f) drawCircle(accent.copy(alpha = (1f - ring) * .55f), r * (1f + ring * 2.4f), goal, style = Stroke(2.5.dp.toPx() * (1f - ring)))
            return@forEach
        }
        val e = ease(p)
        val ctrl = Offset((s.save.x + goal.x) / 2 + k.bend.dp.toPx() / 2, minOf(s.save.y, goal.y) - k.lift.dp.toPx())
        val a = (1 - e) * (1 - e); val b = 2 * e * (1 - e)
        val at = Offset(a * s.save.x + b * ctrl.x + e * e * goal.x, a * s.save.y + b * ctrl.y + e * e * goal.y)
        val size = (p * 6f).coerceAtMost(1f) * (1f - .45f * e)
        val face = cos(p * k.spin * PI).toFloat()
        withTransform({ translate(at.x, at.y); scale(size * abs(face).coerceAtLeast(.12f), size, Offset.Zero) }) {
            drawCircle(Black, r + 1.5.dp.toPx(), Offset.Zero)
            drawCircle(accent, r, Offset.Zero)
            if (abs(face) > .35f) drawText(rupee, topLeft = Offset(-rupee.size.width / 2f, -rupee.size.height / 2f))
        }
    }
    if (gain != null) { // the amount rises off the Save button
        val p = t / .85f
        if (p < 1f) {
            val fade = ((1f - p) / .3f).coerceIn(0f, 1f); val grow = pop(p * 3.5f).coerceAtLeast(0f)
            val at = s.save - Offset(0f, (30f + 64f * out(p)).dp.toPx())
            val box = Size(gain.size.width + 24.dp.toPx(), gain.size.height + 12.dp.toPx())
            withTransform({ translate(at.x, at.y); scale(grow, grow, Offset.Zero) }) {
                drawRoundRect(ink, Offset(-box.width / 2, -box.height / 2), box, CornerRadius(box.height / 2), alpha = fade)
                drawText(gain, topLeft = Offset(-gain.size.width / 2f, -gain.size.height / 2f), alpha = fade)
            }
        }
    }
}

internal fun DrawScope.trail(s: Stage, t: Float, accent: Color, spark: MorphShape, tones: List<Color>) {
    val q = ease(t / RIDE_END)
    val fade = 1f - ((t - RIDE_END) / .14f).coerceIn(0f, 1f)
    if (fade <= 0f) return
    // A glowing tail made of short segments that thin out behind the bike.
    val parts = 14; val tail = minOf(q, .42f)
    val box = Offset(s.mid.x - s.radius, s.mid.y - s.radius); val dia = Size(s.radius * 2, s.radius * 2)
    repeat(parts) { i ->
        val near = (i + 1f) / parts
        drawArc(accent.copy(alpha = near * near * fade), 180f + 180f * (q - tail + tail * i / parts), 180f * tail / parts + .6f, false, box, dia, style = Stroke((2f + 9f * near).dp.toPx(), cap = StrokeCap.Round))
    }
    repeat(30) { i ->
        val born = i / 30f
        val age = (q - born) / .3f
        if (age <= 0f || age >= 1f) return@repeat
        val kick = (12f + (i * 37 % 46)).dp.toPx() * out(age)
        val at = s.at(born - .03f * age, if (i % 3 == 0) -kick else kick * .8f)
        spark.draw(this, at, (6f - i % 3).dp.toPx() * (1f - age), age, i * 47f + age * 200f, tones[i % 4])
    }
}

internal inline fun DrawScope.rider(s: Stage, t: Float, draw: DrawScope.(Size) -> Unit) {
    val leave = (t - RIDE_END) / .08f
    if (leave >= 1f) return
    val q = ease(t / RIDE_END)
    val size = 38.dp.toPx()
    val scale = pop(t / .05f).coerceAtLeast(0f) * (1f - leave.coerceIn(0f, 1f))
    val hop = sin(q * PI * 9).toFloat() * 1.5.dp.toPx()
    val at = s.at(q, size * .40f + hop)
    // A wheelie over the crest: nose up mid-ride, level again on the way down.
    val lean = -90f + 180f * q - 16f * sin(q * PI).toFloat()
    withTransform({ translate(at.x, at.y); rotate(lean, Offset.Zero); scale(scale, scale, Offset.Zero); translate(-size / 2, -size / 2) }) { draw(Size(size, size)) }
}

private fun DrawScope.finale(s: Stage, t: Float, scraps: List<Scrap>, tones: List<Color>, accent: Color, sun: MorphShape, badge: TextLayoutResult?, caption: TextLayoutResult?) {
    val p = (t - RIDE_END) / (1f - RIDE_END)
    if (p <= 0f) return
    val heart = Offset(s.mid.x, s.mid.y - s.radius * .42f)
    repeat(2) { i ->
        val w = (p - i * .06f) / .4f
        if (w > 0f && w < 1f) drawCircle(accent.copy(alpha = (1f - w) * .7f), s.radius * (.35f + 1.05f * out(w)), heart, style = Stroke(10.dp.toPx() * (1f - w)))
    }
    val fall = p * p * size.height * .62f
    val fade = ((1f - p) / .3f).coerceIn(0f, 1f)
    scraps.forEach { b ->
        val o = out(p * 1.5f)
        val at = heart + Offset(
            cos(b.angle).toFloat() * b.speed * size.width * .62f * o + sin(p * 9f + b.sway) * 9.dp.toPx(),
            sin(b.angle).toFloat() * b.speed * size.width * .7f * o + fall * (.7f + b.speed * .4f),
        )
        val color = tones[b.tone].copy(alpha = fade)
        if (b.ribbon) withTransform({ translate(at.x, at.y); rotate(b.turn * p, Offset.Zero); scale(1f, cos(p * b.flip * PI).toFloat().let { if (abs(it) < .1f) .1f else it }, Offset.Zero) }) {
            val w = b.long.dp.toPx(); val h = w * .5f
            drawRoundRect(color, Offset(-w / 2, -h / 2), Size(w, h), CornerRadius(h * .3f))
        } else sun.draw(this, at, b.long.dp.toPx() * .5f, .8f, b.turn * p, color)
    }
    if (badge != null && caption != null) {
        val shut = 1f - ease((p - .74f) / .18f)
        val grow = pop(p / .2f).coerceAtLeast(0f) * shut
        if (grow > .01f) {
            sun.draw(this, heart, 66.dp.toPx() * grow, 1f, -70f * (1f - out(p / .35f)) + 24f * p, Black)
            sun.draw(this, heart, 62.dp.toPx() * grow, 1f, -70f * (1f - out(p / .35f)) + 24f * p, accent)
            withTransform({ translate(heart.x, heart.y); scale(grow, grow, Offset.Zero) }) {
                val total = badge.size.height + caption.size.height
                drawText(badge, topLeft = Offset(-badge.size.width / 2f, -total / 2f))
                drawText(caption, topLeft = Offset(-caption.size.width / 2f, -total / 2f + badge.size.height))
            }
        }
    }
}
