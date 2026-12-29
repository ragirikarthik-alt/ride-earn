package com.rideearn.re.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.composables.icons.lucide.R as L
import com.rideearn.re.logic.Stats
import com.rideearn.re.logic.rupees
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * The one pop-up in the app: a floating card that springs up from the bottom and can be flicked away.
 * [content] gets a `close` that plays the exit first and then runs what it was given.
 */
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.(close: (after: () -> Unit) -> Unit) -> Unit) {
    val c = C; val m = M
    val scope = rememberCoroutineScope()
    val flick = with(androidx.compose.ui.platform.LocalDensity.current) { 130.dp.toPx() }
    val away = remember { Animatable(1f) } // 1 = below the screen, 0 = in place
    var drag by remember { mutableFloatStateOf(0f) }
    var leaving by remember { mutableStateOf(false) }
    val done by rememberUpdatedState(onClose)
    val close: (() -> Unit) -> Unit = { after ->
        if (!leaving) { leaving = true; scope.launch { away.animateTo(1f, m.flat(420f)); after(); done() } }
    }
    LaunchedEffect(Unit) { away.animateTo(0f, m.spring(300f)) }
    Dialog({ close {} }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.apply { setDimAmount(0f); setWindowAnimations(0) } }
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = .58f * (1f - away.value).coerceIn(0f, 1f)) }
                .pointerInput(Unit) { detectTapGestures { close {} } },
            Alignment.BottomCenter,
        ) {
            Column(
                Modifier.navigationBarsPadding().padding(10.dp).widthIn(max = 480.dp).fillMaxWidth()
                    .graphicsLayer { translationY = away.value * (size.height + 80.dp.toPx()) + drag }
                    .clip(RoundedCornerShape(32.dp)).background(c.card).border(1.dp, c.line, RoundedCornerShape(32.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .draggable(rememberDraggableState { d -> drag = (drag + d).coerceAtLeast(0f) }, Orientation.Vertical, onDragStopped = { v ->
                        if (drag > flick || v > 1800f) close {} else Animatable(drag).animateTo(0f, m.spring()) { drag = value }
                    })
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).size(38.dp, 4.dp).background(c.line, CircleShape))
                content(close)
            }
        }
    }
}

/** Question with two answers. */
@Composable
fun Ask(title: String, text: String, yes: String, danger: Boolean, onClose: () -> Unit, extra: (@Composable () -> Unit)? = null, onYes: () -> Unit) = Sheet(onClose) { close ->
    val c = C
    Text(title, color = c.ink, style = T.screen.copy(fontSize = T.screen.fontSize * .8f))
    if (extra != null) { Spacer(Modifier.height(14.dp)); extra() }
    Text(text, Modifier.padding(top = 12.dp, bottom = 20.dp), c.sub, style = T.body)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        PillButton("Cancel", Modifier.weight(1f), false, height = 50.dp) { close {} }
        Box(Modifier.weight(1f).tap(CircleShape, if (danger) c.red else c.ink) { close(onYes) }.height(50.dp), Alignment.Center) {
            Text(yes, color = if (danger) (if (c.dark) Black else Color.White) else c.onInk, style = T.strong)
        }
    }
}

private val Title = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val Long = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH)

/** Day picker that shows how each day went. Swipe for months; tap the title to jump further. */
@Composable
fun CalendarSheet(st: Stats, selected: LocalDate, onClose: () -> Unit, onPick: (LocalDate) -> Unit) = Sheet(onClose) { close ->
    val c = C; val m = M
    val scope = rememberCoroutineScope()
    val now = YearMonth.from(st.today)
    val last = 239 // twenty years back is page 0
    val pager = rememberPagerState(last - ChronoUnit.MONTHS.between(YearMonth.from(selected), now).toInt().coerceIn(0, last)) { last + 1 }
    var pick by remember { mutableStateOf(selected) }
    var jumping by remember { mutableStateOf(false) }
    val month = now.minusMonths((last - pager.currentPage).toLong())
    fun go(to: YearMonth) { scope.launch { pager.animateScrollToPage((last - ChronoUnit.MONTHS.between(to, now).toInt()).coerceIn(0, last), animationSpec = m.flat(260f)) } }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).tap(FieldShape, label = "Choose month") { jumping = !jumping }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val turn = animateFloatAsState(if (jumping) 180f else 0f, m.spring(), label = "turn")
            Rolling(if (jumping) month.year.toString() else month.format(Title), T.screen.copy(fontSize = T.screen.fontSize * .8f), c.ink)
            Glyph(L.drawable.lucide_ic_chevron_down, null, Modifier.padding(start = 4.dp).graphicsLayer { rotationZ = turn.value }, 16.dp, c.sub)
        }
        val step = if (jumping) 12L else 1L
        Arrow(L.drawable.lucide_ic_chevron_left, "Earlier", true) { go(month.minusMonths(step)) }
        Spacer(Modifier.width(6.dp))
        Arrow(L.drawable.lucide_ic_chevron_right, "Later", month < now) { go(minOf(month.plusMonths(step), now)) }
    }
    Spacer(Modifier.height(10.dp))
    AnimatedContent(jumping, transitionSpec = { (fadeIn(m.flat()) + scaleIn(m.spring(), if (targetState) 1.08f else .92f)) togetherWith (fadeOut(m.flat(900f)) + scaleOut(m.flat(), if (targetState) .92f else 1.08f)) }, label = "jump") { months ->
        if (months) Column(Modifier.height(306.dp), Arrangement.spacedBy(8.dp)) {
            repeat(4) { r ->
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(8.dp)) {
                    repeat(3) { i ->
                        val ym = YearMonth.of(month.year, r * 3 + i + 1); val can = ym <= now; val on = ym == month
                        Box(
                            Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = if (can) 1f else .35f }
                                .tap(RoundedCornerShape(16.dp), if (on) c.ink else c.field, enabled = can) { jumping = false; go(ym) }, Alignment.Center,
                        ) { Text(ym.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)), color = if (on) c.onInk else c.ink, style = T.strong) }
                    }
                }
            }
        } else Column(Modifier.height(306.dp)) {
            Row(Modifier.fillMaxWidth().height(24.dp)) { "MTWTFSS".forEach { Text("$it", Modifier.weight(1f).clearAndSetSemantics { }, c.sub, style = T.label, textAlign = TextAlign.Center) } }
            HorizontalPager(pager, Modifier.fillMaxWidth(), beyondViewportPageCount = 1, key = { it }) { page ->
                MonthGrid(st, now.minusMonths((last - page).toLong()), pick) { pick = it }
            }
        }
    }
    val s = st.byDay[pick]
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp).clip(RoundedCornerShape(18.dp)).background(c.field).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (pick == st.today) "Today, ${pick.format(MonthDay)}" else pick.format(Long), color = c.ink, style = T.strong)
            Text(when { s == null -> "Nothing logged"; s.rest -> "Rest day"; s.hit -> "Target hit"; else -> "Below target" }, color = c.sub, style = T.mono)
        }
        if (s != null && !s.rest) Rolling(rupees(s.net), T.monoMid, c.ink)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        PillButton("Today", Modifier.weight(1f), false, height = 50.dp) { pick = st.today; jumping = false; go(now) }
        PillButton(if (s == null) "Log this day" else "Open this day", Modifier.weight(1.6f), height = 50.dp) { close { onPick(pick) } }
    }
}

@Composable
private fun Arrow(icon: Int, label: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.graphicsLayer { alpha = if (on) 1f else .3f }.tap(CircleShape, C.field, enabled = on, onClick = onClick).size(42.dp), Alignment.Center,
) { Glyph(icon, label, size = 16.dp, tint = C.ink) }

@Composable
private fun MonthGrid(st: Stats, month: YearMonth, pick: LocalDate, onPick: (LocalDate) -> Unit) {
    val c = C; val m = M
    val haptic = LocalHapticFeedback.current; val haptics = LocalHaptics.current
    val lead = month.atDay(1).dayOfWeek.value - 1
    Column(Modifier.height(282.dp)) {
        repeat(6) { week ->
            Row(Modifier.fillMaxWidth().height(47.dp)) {
                repeat(7) { col ->
                    val n = week * 7 + col - lead + 1
                    if (n !in 1..month.lengthOfMonth()) { Spacer(Modifier.weight(1f)); return@repeat }
                    val date = month.atDay(n); val s = st.byDay[date]; val on = date == pick; val can = date <= st.today
                    val grow = animateFloatAsState(if (on) 1f else 0f, m.spring(320f), label = "pick")
                    val sun = remember { MorphShape.sun() }
                    val mark = when { s == null -> null; s.rest -> c.onPink; s.hit -> c.accent; else -> c.onOlive }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().selectable(on, remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, can, Role.Button) {
                            if (haptics) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); onPick(date)
                        }.semantics { contentDescription = date.format(Long) }.drawBehind {
                            val v = grow.value
                            val mid = Offset(size.width / 2, size.height / 2 - 2.dp.toPx())
                            if (date == st.today) drawCircle(c.sub, 17.dp.toPx(), mid, style = Stroke(1.2.dp.toPx()), alpha = .6f * (1f - v.coerceIn(0f, 1f)))
                            // The chosen day opens into the same sun the gauge uses.
                            if (v > .01f) sun.draw(this, mid, 20.dp.toPx() * v, v.coerceIn(0f, 1f), 90f * v, c.ink)
                            if (mark != null) drawRoundRect(mark, Offset(size.width / 2 - 7.dp.toPx(), size.height - 5.dp.toPx()), Size(14.dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                        },
                        Alignment.Center,
                    ) { Text("$n", Modifier.padding(bottom = 4.dp).clearAndSetSemantics { }, if (on) c.onInk else c.ink.copy(alpha = if (can) 1f else .28f), style = T.monoMid.copy(fontSize = T.strong.fontSize)) }
                }
            }
        }
    }
}

/** Time picker made of two spinning drums. */
@Composable
fun ClockSheet(title: String, minute: Int, onClose: () -> Unit, latest: Int? = null, onSave: (Int) -> Unit) = Sheet(onClose) { close ->
    val c = C
    var hour by remember { mutableIntStateOf((minute / 60).let { if (it % 12 == 0) 12 else it % 12 }) }
    var min by remember { mutableIntStateOf(minute % 60) }
    var pm by remember { mutableStateOf(minute >= 12 * 60) }
    val value = (hour % 12 + if (pm) 12 else 0) * 60 + min
    val late = latest != null && value > latest
    Text(title, color = c.ink, style = T.screen.copy(fontSize = T.screen.fontSize * .8f))
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(56.dp).background(c.field, RoundedCornerShape(18.dp)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Drum(12, hour - 1, "Hour", { "${it + 1}" }) { hour = it + 1 }
            Text(":", color = c.ink, style = T.big)
            Drum(60, min, "Minute", { "%02d".format(it) }) { min = it }
        }
    }
    Segments(listOf("AM", "PM"), if (pm) 1 else 0, 46.dp, true, style = T.strong) { pm = it == 1 }
    Text(if (late) "The latest possible cutoff is ${clock(latest!!)}." else "Set to ${clock(value)}", Modifier.fillMaxWidth().padding(vertical = 14.dp), if (late) c.red else c.sub, style = T.mono, textAlign = TextAlign.Center)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        PillButton("Cancel", Modifier.weight(1f), false, height = 50.dp) { close {} }
        PillButton("Set time", Modifier.weight(1.6f), enabled = !late, height = 50.dp) { close { onSave(value) } }
    }
}

@Composable
private fun Drum(count: Int, start: Int, label: String, text: (Int) -> String, onChange: (Int) -> Unit) {
    val c = C
    val row = 56.dp
    val first = remember { count * (600 / count) + start } // far from both ends, so it seems endless
    val list = rememberLazyListState(first)
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { row.toPx() }
    val haptic = LocalHapticFeedback.current; val haptics = LocalHaptics.current
    val change by rememberUpdatedState(onChange)
    val scope = rememberCoroutineScope()
    LaunchedEffect(list) {
        var old = first
        snapshotFlow { ((list.firstVisibleItemIndex * rowPx + list.firstVisibleItemScrollOffset) / rowPx).roundToInt() }.collect {
            if (it != old) { old = it; change(it % count); if (haptics) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }
        }
    }
    LazyColumn(Modifier.width(104.dp).height(row * 3).semantics { contentDescription = label }, list, PaddingValues(vertical = row), flingBehavior = rememberSnapFlingBehavior(list)) {
        items(1200) { i ->
            Box(Modifier.fillMaxWidth().height(row).graphicsLayer {
                val off = ((i - list.firstVisibleItemIndex) * rowPx - list.firstVisibleItemScrollOffset) / rowPx
                val near = (1f - abs(off) / 1.6f).coerceIn(0f, 1f)
                rotationX = (-off * 42f).coerceIn(-80f, 80f); cameraDistance = 14f
                scaleX = .7f + .3f * cos((1f - near) * PI / 2).toFloat(); scaleY = scaleX; alpha = .15f + .85f * near * near
            }.pointerInput(Unit) { detectTapGestures { scope.launch { list.animateScrollToItem(i) } } }, Alignment.Center) {
                Text(text(i % count), color = c.ink, style = T.big)
            }
        }
    }
}

/** Bike and living share one bar; drag the sun to move the line between them. */
@Composable
fun SplitBar(pct: Int, onChange: (Int) -> Unit, onDone: () -> Unit) {
    val c = C; val m = M
    val at = animateFloatAsState(pct / 100f, m.spring(700f), label = "split")
    val held = remember { mutableStateOf(false) }
    val grip = animateFloatAsState(if (held.value) 1f else 0f, m.spring(420f), label = "grip")
    val sun = remember { MorphShape.sun() }
    val haptic = LocalHapticFeedback.current; val haptics = LocalHaptics.current
    val now by rememberUpdatedState(pct); val change by rememberUpdatedState(onChange); val done by rememberUpdatedState(onDone)
    fun set(x: Float, width: Int) {
        val v = ((x / width * 20).roundToInt() * 5).coerceIn(5, 95)
        if (v != now) { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); change(v) }
    }
    Canvas(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics { contentDescription = "Bike share, $pct percent"; progressBarRangeInfo = ProgressBarRangeInfo(pct.toFloat(), 5f..95f, 17); setProgress { change((it / 5).roundToInt() * 5); done(); true } }
            .pointerInput(Unit) { detectTapGestures { set(it.x, size.width); done() } }
            .pointerInput(Unit) { detectHorizontalDragGestures({ held.value = true }, { held.value = false; done() }, { held.value = false; done() }) { ch, _ -> ch.consume(); set(ch.position.x, size.width) } },
    ) {
        val h = 14.dp.toPx(); val y = (size.height - h) / 2; val x = size.width * at.value; val r = CornerRadius(h / 2)
        drawRoundRect(c.field, Offset(0f, y), Size(size.width, h), r)
        drawRoundRect(c.ink, Offset(0f, y), Size(x, h), r)
        drawCircle(c.card, (16f + 3f * grip.value).dp.toPx(), Offset(x, size.height / 2))
        sun.draw(this, Offset(x, size.height / 2), (12f + 4f * grip.value).dp.toPx(), grip.value.coerceIn(0f, 1f), at.value * 720f, c.accent)
    }
}
