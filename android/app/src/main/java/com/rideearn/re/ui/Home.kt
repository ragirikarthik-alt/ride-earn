package com.rideearn.re.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as L
import com.rideearn.re.logic.Stats
import com.rideearn.re.logic.grouped
import com.rideearn.re.logic.rupees
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val MonthDay: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
fun clock(minute: Int): String = LocalTime.of(minute / 60 % 24, minute % 60).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))

@Composable
fun Header(title: @Composable () -> Unit, subtitle: @Composable () -> Unit, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) { title(); subtitle() }
        ThemeButton()
        Box(Modifier.tap(CircleShape, onClick = onMenu).size(44.dp), Alignment.Center) { Glyph(L.drawable.lucide_ic_equal, "Look and feel", tint = C.ink, size = 20.dp) }
    }
}

/** Sun and moon trade places; the theme then opens up from the button itself. */
@Composable
private fun ThemeButton() {
    val c = C; val flip = LocalThemeFlip.current
    val at = animateFloatAsState(if (c.dark) 1f else 0f, M.spring(160f), label = "theme")
    val spot = remember { arrayOf(Offset.Zero) }
    Box(Modifier.onGloballyPositioned { spot[0] = it.boundsInRoot().center }.tap(CircleShape, label = if (c.dark) "Switch to light" else "Switch to dark") { flip(spot[0]) }.size(44.dp), Alignment.Center) {
        Glyph(L.drawable.lucide_ic_moon, "Dark theme".takeIf { !c.dark }, Modifier.graphicsLayer { val v = 1f - at.value; rotationZ = -90f * at.value; scaleX = v; scaleY = v; alpha = v.coerceIn(0f, 1f) }, 20.dp, c.ink)
        Glyph(L.drawable.lucide_ic_sun, "Light theme".takeIf { c.dark }, Modifier.graphicsLayer { val v = at.value; rotationZ = 90f * (1f - v); scaleX = v; scaleY = v; alpha = v.coerceIn(0f, 1f) }, 20.dp, c.ink)
    }
}

/** Shared page frame: status bar, side margins, and room for the dock or the keyboard at the bottom. */
@Composable
fun Page(scroll: ScrollState = rememberScrollState(), followKeyboard: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val open by remember(density) { derivedStateOf { ime.getBottom(density) > 0 } } // changes twice per keyboard, not once per frame
    if (followKeyboard) LaunchedEffect(open) {
        // Stay pinned to the end while the keyboard slides, so Save is always visible above it.
        if (open) snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) }
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 16.dp).padding(top = 12.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        content()
        if (!open) Spacer(Modifier.navigationBarsPadding().height(72.dp)) else Spacer(Modifier.height(0.dp))
    }
}

@Composable
fun HomeScreen(vm: Vm, st: Stats, focusLog: Int, onMenu: () -> Unit) {
    val c = C
    val day = vm.logDate ?: st.today
    val logged = st.byDay[day]
    val draft = vm.draft(st)
    val typing = vm.gross.isNotEmpty() || vm.fuel.isNotEmpty()
    val shown = if (typing) draft else logged
    val net = shown?.net ?: 0
    val target = if (shown != null && shown.target > 0) shown.target else st.settings.dailyTarget
    var picking by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusLog) { if (focusLog > 0) { withFrameNanos { }; runCatching { focus.requestFocus() } } }

    // Opening: a ride over the empty half circle, then everything else arrives in its wake.
    val motion = M.on
    val intro = remember { Animatable(if (vm.opened || !motion || focusLog > 0) 1f else 0f) }
    LaunchedEffect(Unit) { vm.opened = true; if (intro.value < 1f) { withFrameNanos { }; intro.animateTo(1f, tween(1_800, easing = LinearEasing)) } }
    LaunchedEffect(focusLog) { if (focusLog > 0) intro.snapTo(1f) } // someone in a hurry to log
    fun Modifier.arrive(from: Float) = graphicsLayer {
        val p = ((intro.value - from) / .3f).coerceIn(0f, 1f)
        alpha = p; translationY = (1f - pop(p)) * 46.dp.toPx()
    }

    Page(followKeyboard = true) {
        Header(
            title = {
                Row(Modifier.clip(FieldShape).clickable(onClickLabel = "Pick another day") { picking = true }, verticalAlignment = Alignment.CenterVertically) {
                    Rolling(day.format(MonthDay), T.screen, c.ink)
                    Glyph(L.drawable.lucide_ic_chevron_down, null, Modifier.padding(start = 4.dp), 16.dp, c.sub)
                }
            },
            subtitle = { Text("${st.settings.bikeShort} · ${st.percent}%", color = c.sub, style = T.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            onMenu = onMenu,
        )
        Row(Modifier.fillMaxWidth().arrive(.28f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Badge("${st.streak}d", L.drawable.lucide_ic_flame, c.accent, Black, "${st.streak} day streak")
            val pct = if (target > 0) (net * 100 / target).coerceIn(0, 999) else 0
            Badge("$pct%", L.drawable.lucide_ic_zap, c.pink, if (c.dark) c.ink else Black, "$pct percent of the day's target")
            AnimatedVisibility(vm.logDate != null, enter = fadeIn(M.flat()) + expandHorizontally(M.flat()), exit = fadeOut(M.flat()) + shrinkHorizontally(M.flat())) {
                PillButton("Today", filled = false, height = 36.dp) { vm.pickDate(null) }
            }
            Spacer(Modifier.weight(1f))
            val resting = logged?.rest == true
            val fill = animateFloatAsState(if (resting) 1f else 0f, M.flat(), label = "rest")
            Row(
                Modifier.semantics { contentDescription = if (resting) "Rest day, marked" else "Mark as rest day" }
                    .tap(CircleShape, if (resting) c.ink else c.card, c.line) { vm.toggleRest() }.height(36.dp).padding(horizontal = 16.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Glyph(L.drawable.lucide_ic_moon, null, Modifier.graphicsLayer { rotationZ = -40f * fill.value }, 14.dp, if (resting) c.accent.takeIf { !c.dark } ?: c.onInk else c.ink)
                Text("Rest Day", color = if (resting) c.onInk else c.ink, style = T.label)
            }
        }
        Gauge(st, net >= target && target > 0 && shown != null && !shown.rest) { intro.value }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
            QuickLog(vm, st, focus, Modifier.arrive(.42f).weight(1f).fillMaxHeight())
            ShiftCard(vm, st, day, net, typing, Modifier.arrive(.54f).weight(1f).fillMaxHeight())
        }
    }

    if (picking) CalendarSheet(st, day, { picking = false }) { vm.pickDate(it) }
}

@Composable
private fun Badge(text: String, icon: Int, color: Color, ink: Color, label: String) {
    // A little hop whenever the number changes.
    val pop = remember { Animatable(1f) }
    val spec = M.spring<Float>(500f); val on = M.on
    var last by remember { mutableStateOf(text) }
    LaunchedEffect(text) { if (text != last && on) { last = text; pop.snapTo(.86f); pop.animateTo(1f, spec) } }
    Column(
        Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.size(48.dp).background(color, CircleShape).clearAndSetSemantics { contentDescription = label },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(text, color = ink, style = T.monoBold)
        Glyph(icon, null, size = 11.dp, tint = ink)
    }
}

@Composable
private fun Gauge(st: Stats, hit: Boolean, intro: () -> Float) {
    val c = C; val m = M
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    val ready by remember { derivedStateOf { intro() > .52f } }
    LaunchedEffect(st.progress, ready) { if (ready) progress.animateTo(st.progress, m.spring(60f)) }
    val born = animateFloatAsState(if (ready) 1f else 0f, m.spring(240f), label = "born")
    val bike = painterResource(L.drawable.lucide_ic_motorbike)
    val spark = remember { MorphShape.spark() }; val road = remember { Stage() }
    val tones = listOf(c.accent, c.ink, c.red, c.onMint)
    val sun = animateFloatAsState(if (hit) 1f else 0f, m.spring(200f), label = "sun")
    val next = listOf(.25f, .5f, .75f, 1f).firstOrNull { it > st.progress } ?: 1f
    val marker = animateFloatAsState(next, m.spring(120f), label = "marker")
    val thumb = remember { MorphShape.sun() }
    val flag = painterResource(L.drawable.lucide_ic_flag)
    val measurer = rememberTextMeasurer()
    val goalName = remember(next, c) { measurer.measure("${(next * 100).toInt()}%", T.monoBold.copy(color = c.ink)) }
    val stage = LocalStage.current
    SideEffect { stage.progress = st.progress }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val finish = st.daysToGo?.let { st.today.plusDays(it) }
    val pages = listOf(
        (if (st.paceIsTarget) "Days at Target Pace" else "Days to Go") to (st.daysToGo?.let { grouped(it) } ?: "—"),
        "Showroom Date" to (finish?.format(DateTimeFormatter.ofPattern(if (finish.year == st.today.year) "MMM d" else "MMM yyyy", Locale.ENGLISH)) ?: "—"),
        "Still to Save" to rupees(st.left),
        "Daily Pace" to rupees(st.pace.toLong()),
    )
    Box(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), Alignment.BottomCenter) {
        Canvas(
            Modifier.fillMaxWidth(.76f).aspectRatio(2f).onGloballyPositioned {
                // The same centre and radius the arc is drawn with below.
                val inset = with(density) { 8.dp.toPx() }
                stage.radius = it.size.width / 2f - inset
                stage.mid = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height - inset / 4)
            }.semantics { contentDescription = "${st.percent}% of the bike saved, next milestone ${(next * 100).toInt()}%" },
        ) {
            val inset = 8.dp.toPx()
            val r = size.width / 2 - inset
            val mid = Offset(size.width / 2, size.height - 2.dp.toPx())
            fun on(p: Float) = (PI * (1 + p)).let { Offset(mid.x + r * cos(it).toFloat(), mid.y + r * sin(it).toFloat()) }
            fun arc(color: Color, radius: Float, from: Float, sweep: Float, stroke: Stroke) =
                drawArc(color, from, sweep, false, Offset(mid.x - radius, mid.y - radius), Size(radius * 2, radius * 2), style = stroke)
            val p = progress.value.coerceIn(0f, 1f)
            val t = intro(); val q = ease(t * .64f / RIDE_END)
            arc(c.groove, r - 25.dp.toPx(), 180f, 180f * q, Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            // Anchored to the finish, so the dots stay still while the solid line eats them.
            val w = 5.5.dp.toPx()
            clipRect(left = -40.dp.toPx(), right = if (q < 1f) mid.x - r * cos(PI * q).toFloat() else size.width + 40.dp.toPx(), top = -40.dp.toPx(), bottom = size.height + 40.dp.toPx()) { arc(c.dots, r, 0f, -180f * (1f - p), Stroke(w, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * .55f, w * 1.75f)))) }
            if (p > 0f) arc(c.ink, r, 180f, 180f * p, Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
            if (st.progress < 1f) { // the next milestone, flagged and named
                val pole = on(marker.value); val v = born.value.coerceAtLeast(0f)
                drawCircle(c.bg, 13.dp.toPx() * v, pole)
                drawCircle(c.red, 10.dp.toPx() * v, pole)
                val f = 11.dp.toPx() * v
                if (f > 1f) translate(pole.x - f / 2, pole.y - f / 2) { with(flag) { draw(Size(f, f), colorFilter = ColorFilter.tint(Color.White)) } }
                val away = r + 27.dp.toPx(); val a = PI * (1 + marker.value)
                val name = Offset(mid.x + away * cos(a).toFloat(), mid.y + away * sin(a).toFloat())
                drawText(goalName, topLeft = name - Offset(goalName.size.width / 2f, goalName.size.height / 2f), alpha = v.coerceIn(0f, 1f))
            }
            val s = sun.value
            drawCircle(c.bg, (11f + 3f * s).dp.toPx() * born.value.coerceAtLeast(0f), on(p))
            thumb.draw(this, on(p), (8.5f + 4f * s).dp.toPx() * born.value.coerceAtLeast(0f), s.coerceIn(0f, 1f), p * 540f + s * 120f, c.accent)
            if (t > 0f && t < 1f) {
                road.mid = mid; road.radius = r
                trail(road, t * .64f, c.accent, spark, tones)
                rider(road, t * .64f) { box -> with(bike) { draw(box, colorFilter = ColorFilter.tint(c.ink)) } }
            }
        }
        Column(Modifier.graphicsLayer { val p = ((intro() - .3f) / .3f).coerceIn(0f, 1f); alpha = p; scaleX = .8f + .2f * pop(p); scaleY = scaleX }, horizontalAlignment = Alignment.CenterHorizontally) {
            val (label, now) = pages[page]
            val value = if (ready) now else now.map { if (it.isDigit()) '0' else it }.joinToString("")
            Label(label)
            Row(Modifier.width(196.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.tap(CircleShape) { page = (page + pages.size - 1) % pages.size }.size(40.dp), Alignment.Center) { Glyph(L.drawable.lucide_ic_chevron_left, "Previous figure", size = 16.dp, tint = c.ink) }
                Box(Modifier.weight(1f).height(46.dp), Alignment.Center) { Rolling(value, if (value.length > 5) T.big.copy(fontSize = T.head.fontSize * 1.4f) else T.huge, c.ink) }
                Box(Modifier.tap(CircleShape) { page = (page + 1) % pages.size }.size(40.dp), Alignment.Center) { Glyph(L.drawable.lucide_ic_chevron_right, "Next figure", size = 16.dp, tint = c.ink) }
            }
            Text("${rupees(st.saved)} / ${rupees(st.settings.price)}", color = c.sub, style = T.mono)
        }
    }
}

@Composable
private fun QuickLog(vm: Vm, st: Stats, focus: FocusRequester, modifier: Modifier) {
    val c = C
    val fuelFocus = remember { FocusRequester() }
    val filled = vm.gross.isNotEmpty() || vm.fuel.isNotEmpty()
    val clear = animateFloatAsState(if (filled) 45f else 0f, M.spring(), label = "clear")
    Card(modifier) {
        Row(Modifier.fillMaxWidth().height(24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Quick Log", color = c.ink, style = T.head)
            Box(Modifier.tap(CircleShape) { if (filled) { vm.gross = ""; vm.fuel = "" } else focus.requestFocus() }.size(32.dp), Alignment.Center) {
                Glyph(L.drawable.lucide_ic_plus, if (filled) "Clear" else "Type an amount", Modifier.graphicsLayer { rotationZ = clear.value }, tint = c.ink)
            }
        }
        Spacer(Modifier.height(8.dp))
        Segments(listOf("Add", "Replace"), if (vm.replace) 1 else 0, 40.dp, false) { vm.setMode(it == 1) }
        Label("Shift Gross", Modifier.padding(top = 8.dp, bottom = 4.dp))
        Field(vm.gross, { vm.gross = it }, "Shift gross", Modifier.focusRequester(focus), 42.dp, T.monoMid, "₹", true, ime = ImeAction.Next, onIme = { fuelFocus.requestFocus() })
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(5.dp)) {
            st.settings.chips.forEach { chip ->
                Box(Modifier.weight(1f).tap(RoundedCornerShape(8.dp), c.field, c.line) { vm.gross = ((vm.gross.toLongOrNull() ?: 0) + chip).coerceAtMost(99_999_999).toString() }.height(32.dp), Alignment.Center) {
                    Text("+$chip", color = c.ink, style = T.monoBold, maxLines = 1, softWrap = false)
                }
            }
        }
        Label("Fuel Deduct", Modifier.padding(top = 8.dp, bottom = 4.dp))
        Field(vm.fuel, { vm.fuel = it }, "Fuel or expense", Modifier.focusRequester(fuelFocus), height = 36.dp, style = T.mono, prefix = "₹", number = true)
    }
}

@Composable
private fun ShiftCard(vm: Vm, st: Stats, day: LocalDate, net: Long, typing: Boolean, modifier: Modifier) {
    val c = C
    val focus = LocalFocusManager.current; val stage = LocalStage.current
    val s = st.settings
    val logged = st.byDay[day]
    val hit = s.dailyTarget > 0 && net >= s.dailyTarget
    val ring = animateFloatAsState(if (s.dailyTarget > 0) (net.toFloat() / s.dailyTarget).coerceIn(0f, 1f) else 0f, M.flat(200f), label = "ring")
    Card(modifier, c.accent, outlined = false) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(if (vm.logDate == null) "Today's\nShift Net" else "${day.format(MonthDay)}\nShift Net", color = Black, style = T.strong)
            Canvas(Modifier.size(16.dp)) {
                drawCircle(Black.copy(alpha = .18f), style = Stroke(2.5.dp.toPx()))
                drawArc(Black, -90f, 360f * ring.value, false, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        Rolling(rupees(net), if (net > 99_999) T.monoBig else T.big, Black)
        val typed = (vm.gross.toLongOrNull() ?: 0) - (vm.fuel.toLongOrNull() ?: 0)
        Text(
            when {
                typing && vm.replace -> "Replacing entry"
                typing -> "Adding ${if (typed >= 0) "+" else ""}${rupees(typed)} net"
                logged?.rest == true -> "Rest day"
                logged == null -> "Nothing logged yet"
                hit -> "Target hit!"
                else -> "Logged"
            }, Modifier.animateContentSize(), Black, style = T.mono, maxLines = 1,
        )
        Text("Target: ${rupees(s.dailyTarget)}/day", Modifier.padding(top = 2.dp), Black.copy(alpha = .75f), style = T.label, maxLines = 1)
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        val ready = animateFloatAsState(if (typing) 1f else 0f, M.flat(), label = "ready")
        Box(
            Modifier.fillMaxWidth().onGloballyPositioned { stage.save = it.boundsInRoot().center }.tap(CircleShape, enabled = typing) { focus.clearFocus(); vm.save() }.drawBehind { drawRect(Black, alpha = .1f + .9f * ready.value) }.height(44.dp),
            Alignment.Center,
        ) { BasicText("Save Shift", style = T.strong, color = { lerp(Black.copy(alpha = .6f), Color.White, ready.value) }) }
        Text("Cutoff ${clock(s.cutoffMinute)}", Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), Black.copy(alpha = .8f), style = T.mono, maxLines = 1)
    }
}
