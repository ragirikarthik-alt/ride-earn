package com.rideearn.re.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as L
import com.rideearn.re.data.Shift
import com.rideearn.re.logic.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** @param visible true once this page is on screen; charts wait for it before growing in. */
@Composable
fun AnalyticsScreen(vm: Vm, st: Stats, visible: Boolean, onMenu: () -> Unit, onEdit: (LocalDate) -> Unit) {
    val c = C; val m = M
    var period by rememberSaveable { mutableStateOf(Period.Month) }
    var back by rememberSaveable { mutableIntStateOf(0) } // how many periods before the current one
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val anchor = when (period) {
        Period.Week -> st.today.minusWeeks(back.toLong())
        Period.Month -> st.today.withDayOfMonth(1).minusMonths(back.toLong())
        Period.Year -> st.today.withDayOfYear(1).minusYears(back.toLong())
    }
    val sum = remember(st, period, anchor) { st.summary(period, anchor) }
    val name = when (period) {
        Period.Week -> "${sum.from.format(MonthDay)} – ${sum.to.format(MonthDay)}"
        Period.Month -> anchor.format(MonthYear)
        Period.Year -> anchor.year.toString()
    }
    val day = picked?.let(LocalDate::parse)?.takeIf { it in sum.from..sum.to }

    Page {
        Header(
            title = { Text("Analytics", color = c.ink, style = T.screen) },
            subtitle = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(back to name, transitionSpec = {
                        val dir = if (targetState.first > initialState.first) -1 else 1
                        (slideInHorizontally(m.spring()) { it / 3 * dir } + fadeIn(m.flat())) togetherWith (slideOutHorizontally(m.spring()) { -it / 3 * dir } + fadeOut(m.flat(900f)))
                    }, label = "period") { Text(it.second, color = c.sub, style = T.subtitle) }
                    Box(Modifier.tap(CircleShape) { back++ }.size(40.dp), Alignment.Center) { Glyph(L.drawable.lucide_ic_chevron_left, "Earlier", size = 16.dp, tint = c.ink) }
                    val can = back > 0
                    Box(Modifier.graphicsLayer { alpha = if (can) 1f else .25f }.tap(CircleShape, enabled = can) { back-- }.size(40.dp), Alignment.Center) { Glyph(L.drawable.lucide_ic_chevron_right, "Later", size = 16.dp, tint = c.ink) }
                }
            },
            onMenu = onMenu,
        )
        Segments(Period.entries.map { it.name }, period.ordinal, 46.dp, true, track = c.card, style = T.strong) { period = Period.entries[it]; back = 0; picked = null }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val split = sum.saved != sum.total
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Metric("Total Earned", rupees(sum.total), if (split) "${rupees(sum.saved)} to bike" else "Net to bike", c.pink, c.onPink, Modifier.weight(1f))
                Metric("Daily Avg", rupees(sum.average), "Per active shift", c.mint, c.onMint, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Metric("Best Day", rupees(sum.best?.net ?: 0), sum.best?.day?.format(MonthDay) ?: "No shifts yet", c.olive, c.onOlive, Modifier.weight(1f))
                Metric("Active Days", "${sum.active} / ${sum.elapsed}", "Consistency", c.card, c.ink, Modifier.weight(1f), true)
            }
        }
        if (period == Period.Month) Card {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Text("Shift Heatmap", Modifier.weight(1f), c.ink, style = T.head)
                Legend("Hit", c.accent); Legend("Below", c.olive); Legend("Rest", c.pink)
            }
            Heatmap(st, YearMonth.from(anchor), day, visible) { picked = if (picked == it.toString()) null else it.toString() }
            DayDetail(st, day, { vm.delete(it) }, onEdit)
        }
        Card {
            val bar = sum.bars.find { day != null && day in it.from..it.to }?.takeIf { period != Period.Month }
            Row(Modifier.fillMaxWidth().height(24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(when (period) { Period.Week -> "Week Trend"; Period.Month -> "${anchor.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))} Trend"; Period.Year -> "$name Trend" }, color = c.ink, style = T.head)
                Text(if (bar != null && period == Period.Year) rupees(bar.value) else "Target: ${rupees(st.settings.dailyTarget)}/d", color = c.sub, style = T.mono)
            }
            Chart(sum.bars, if (period == Period.Week) st.settings.dailyTarget else null, bar, visible, "$period$back") {
                if (period == Period.Month) return@Chart
                picked = if (it == bar) null else it.from.toString()
            }
            if (period == Period.Week) DayDetail(st, day, { vm.delete(it) }, onEdit)
        }
    }
}

@Composable
private fun Metric(title: String, value: String, note: String, color: Color, tone: Color, modifier: Modifier, outlined: Boolean = false) {
    val c = C
    Card(modifier, color, outlined) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(title, color = c.ink, style = T.label)
            Canvas(Modifier.size(11.dp)) { drawCircle(tone, style = Stroke(2.dp.toPx())) }
        }
        Row(Modifier.padding(top = 10.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(tone, CircleShape))
            Column {
                Rolling(value, T.monoBig, c.ink)
                Text(note, color = c.ink.copy(alpha = .72f), style = T.label, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Legend(text: String, color: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(Modifier.size(9.dp).background(color, RoundedCornerShape(3.dp))); Label(text)
}

@Composable
private fun Heatmap(st: Stats, month: YearMonth, picked: LocalDate?, visible: Boolean, onPick: (LocalDate) -> Unit) {
    val c = C; val on = M.on; val spec = M.flat<Float>(45f)
    val lead = month.atDay(1).dayOfWeek.value - 1
    // One clock drives the whole grid; each cell reads its own slice of it while drawing.
    val wave = remember { Animatable(0f) }
    var played by remember { mutableStateOf<YearMonth?>(null) }
    LaunchedEffect(month, visible) { if (visible && played != month) { played = month; if (on) { wave.snapTo(0f); wave.animateTo(1f, spec) } else wave.snapTo(1f) } }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), Arrangement.spacedBy(4.dp)) {
        "MTWTFSS".forEach { Text(it.toString(), Modifier.weight(1f).clearAndSetSemantics { }, c.sub, style = T.label, textAlign = TextAlign.Center) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat((lead + month.lengthOfMonth() + 6) / 7) { week ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                repeat(7) { col ->
                    val n = week * 7 + col - lead + 1
                    if (n !in 1..month.lengthOfMonth()) { Spacer(Modifier.weight(1f)); return@repeat }
                    val date = month.atDay(n); val s = st.byDay[date]
                    val (color, state) = when {
                        s == null -> c.field to "not logged"
                        s.rest -> c.pink to "rest day"
                        s.hit -> c.accent to "target hit, ${rupees(s.net)}"
                        else -> c.olive to "below target, ${rupees(s.net)}"
                    }
                    val ring = animateFloatAsState(if (date == picked) 1f else 0f, M.spring(500f), label = "ring")
                    Box(
                        Modifier.weight(1f).height(37.dp).graphicsLayer {
                            val t = (wave.value * 1.9f - (week + col) * .075f).coerceIn(0f, 1f)
                            val e = 1f - (1f - t) * (1f - t) * (1f - t)
                            alpha = e; scaleX = .55f + .45f * e; scaleY = scaleX
                        }.clip(RoundedCornerShape(9.dp)).background(color)
                            .clickable(enabled = date <= st.today) { onPick(date) }
                            .drawBehind {
                                val v = ring.value
                                if (v > 0.01f) drawRoundRect(c.ink, cornerRadius = CornerRadius(9.dp.toPx()), style = Stroke(4.dp.toPx() * v))
                            }.semantics { contentDescription = "${date.format(MonthDay)}, $state" },
                        Alignment.Center,
                    ) {
                        val ink = when { s == null -> c.sub; s.hit -> Black; else -> c.ink }
                        Text("$n", Modifier.clearAndSetSemantics { }, ink.copy(alpha = if (date > st.today) .5f else 1f), style = T.monoBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayDetail(st: Stats, day: LocalDate?, onDelete: (Shift) -> Unit, onEdit: (LocalDate) -> Unit) {
    val c = C
    var last by remember { mutableStateOf(day) }
    if (day != null) last = day // keeps the text in place while the row folds away
    AnimatedVisibility(day != null, enter = expandVertically(M.flat()) + fadeIn(M.flat()), exit = shrinkVertically(M.flat()) + fadeOut(M.flat())) {
        val date = last ?: return@AnimatedVisibility
        val s = st.byDay[date]
        Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(FieldShape).background(c.field).border(1.dp, c.line, FieldShape).padding(start = 12.dp, end = 12.dp, top = 10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${date.format(MonthDay)} · ${when { s == null -> "Not logged"; s.rest -> "Rest Day"; s.hit -> "Target Hit"; else -> "Below Target" }}", color = c.ink, style = T.strong)
                    if (s != null && !s.rest) Text("Gross ${rupees(s.gross)} · Fuel ${rupees(-s.fuel)}", color = c.sub, style = T.mono)
                }
                if (s != null && !s.rest) Column(horizontalAlignment = Alignment.End) { Label("Net"); Rolling(rupees(s.net), T.monoMid, c.ink) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.End) {
                if (s != null) SmallAction("Delete", L.drawable.lucide_ic_trash_2) { onDelete(s) }
                SmallAction(if (s == null || s.rest) "Log" else "Edit", L.drawable.lucide_ic_pencil) { onEdit(date) }
            }
        }
    }
}

@Composable
private fun SmallAction(text: String, icon: Int, onClick: () -> Unit) = Row(
    Modifier.tap(CircleShape, onClick = onClick).height(40.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
) { Glyph(icon, null, size = 13.dp, tint = C.ink); Text(text, color = C.ink, style = T.label) }

@Composable
private fun Chart(bars: List<Bar>, target: Long?, picked: Bar?, visible: Boolean, id: String, onPick: (Bar) -> Unit) {
    val c = C; val m = M
    var grown by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (visible) grown = true }
    val top = (maxOf(bars.maxOfOrNull { it.value } ?: 0, target ?: 0).coerceAtLeast(1) * 1.08f)
    val line = animateFloatAsState((target ?: 0) / top, m.flat(200f), label = "target")
    key(id) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp).drawBehind {
            if (target == null || target <= 0) return@drawBehind
            val y = 136.dp.toPx() * (1f - line.value)
            drawLine(c.red, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
        }) {
            bars.forEachIndexed { i, b ->
                val h = remember { Animatable(0f) }
                val goal = if (grown) (b.value / top).coerceAtLeast(0f) else 0f
                // Later bars get softer springs, which reads as a wave without any timers.
                LaunchedEffect(goal) { h.animateTo(goal, m.spring(260f / (1f + i * .22f))) }
                val sel = animateFloatAsState(if (b == picked) 1f else 0f, m.flat(), label = "sel")
                Column(
                    Modifier.weight(1f).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { onPick(b) }
                        .semantics(mergeDescendants = true) { contentDescription = "${b.from.format(MonthDay)}: ${rupees(b.value)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.fillMaxWidth().height(136.dp)) {
                        val w = minOf(size.width * .62f, 32.dp.toPx())
                        val tall = (size.height * h.value).coerceIn(0f, size.height)
                        val r = 5.dp.toPx()
                        val x = (size.width - w) / 2
                        drawRect(c.line, Offset(x, size.height - 2.dp.toPx()), Size(w, 2.dp.toPx()))
                        if (tall > 1f) drawRoundRect(lerp(c.ink, if (c.dark) c.accent else c.red, sel.value), Offset(x, size.height - tall), Size(w, tall), CornerRadius(minOf(r, tall / 2)))
                    }
                    Text(b.label, Modifier.padding(top = 6.dp).clearAndSetSemantics { }, c.sub, style = T.mono, maxLines = 1)
                }
            }
        }
    }
}
