package com.rideearn.re.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as Sys
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.composables.icons.lucide.R as L
import com.rideearn.re.data.Accent
import com.rideearn.re.data.AppIcon
import com.rideearn.re.data.MotionStyle
import com.rideearn.re.data.Reminder
import com.rideearn.re.data.Settings
import com.rideearn.re.data.ThemeMode
import com.rideearn.re.logic.Stats
import com.rideearn.re.logic.fill
import com.rideearn.re.notify.Kind
import com.rideearn.re.notify.Reminders

private const val MAX_CUTOFF = 12 * 60

@SuppressLint("BatteryLife") // side-loaded personal app; the whole point is alarms that always fire
@Composable
fun SettingsScreen(vm: Vm, st: Stats, onMenu: () -> Unit) {
    val c = C; val s = st.settings; val context = LocalContext.current
    var notify by remember { mutableStateOf(true) }
    var battery by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        notify = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose { }
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { u -> vm.export(u, false) } }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { u -> vm.export(u, true) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::readBackup) }
    var clearing by remember { mutableStateOf(false) }
    var clockFor by remember { mutableStateOf<ClockAsk?>(null) }

    Page {
        Header({ Text("Goal & Settings", color = c.ink, style = T.screen) }, { Text("100% Offline-first", color = c.sub, style = T.subtitle) }, onMenu)

        Card {
            Title("Goal Configuration")
            Caption("Target RE Bike Model")
            AutoField(s.bike, "Bike model", style = T.body, valid = { it.isNotBlank() }) { v -> vm.edit { it.copy(bike = v.trim()) } }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { Caption("Target Price"); Money(s.price, "Target price", 1) { v -> vm.edit { it.copy(price = v) } } }
                Column(Modifier.weight(1f)) { Caption("Daily Target"); Money(s.dailyTarget, "Daily target", 1) { v -> vm.edit { it.copy(dailyTarget = v) } } }
            }
            Caption("Already Saved Before This App")
            Money(s.alreadySaved, "Already saved", 0) { v -> vm.edit { it.copy(alreadySaved = v) } }
            Line()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Late-Night Cutoff Hour", color = c.ink, style = T.strong); Label("Logs before cutoff count to yesterday") }
                TimeChip(s.cutoffMinute) { clockFor = ClockAsk("Late-Night Cutoff", s.cutoffMinute, MAX_CUTOFF) { m -> vm.edit { it.copy(cutoffMinute = m) } } }
            }
            Line()
            Label("Savings Allocation Rule", Modifier.padding(bottom = 6.dp))
            Segments(listOf("100% Net", "Fixed % Split"), if (s.split) 1 else 0, 46.dp, true) { i -> vm.edit { it.copy(split = i == 1) } }
            Fold(s.split) {
                var pct by remember(s.splitPct) { mutableIntStateOf(s.splitPct) }
                Column(Modifier.padding(top = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Bike $pct%", color = c.ink, style = T.monoBold); Text("Living ${100 - pct}%", color = c.sub, style = T.monoBold)
                    }
                    SplitBar(pct, { pct = it }) { vm.edit { it.copy(splitPct = pct) } }
                }
            }
            Label("Rule and daily target apply to shifts you log from now on.", Modifier.padding(top = 10.dp))
        }

        Card {
            Title("Quick Log & Pace")
            Caption("Quick-Add Chips")
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                s.chips.forEachIndexed { i, chip ->
                    AutoField(chip.toString(), "Quick-add chip ${i + 1}", Modifier.weight(1f), 42.dp, number = true, valid = { (it.toLongOrNull() ?: 0) in 1..9999 }) { v ->
                        vm.edit { it.copy(chips = it.chips.toMutableList().also { l -> l[i] = v.toLong() }) }
                    }
                }
            }
            Caption("Days to Go Uses Your Last")
            val spans = listOf(7, 14, 30, 90)
            Segments(spans.map { "$it days" }, spans.indexOf(s.paceDays).coerceAtLeast(0), 42.dp, true) { i -> vm.edit { it.copy(paceDays = spans[i]) } }
        }

        Card {
            Title("App Icon")
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
                AppIcon.entries.forEach { icon -> IconChoice(icon, icon == s.icon, Modifier.weight(1f)) { vm.edit { it.copy(icon = icon) } } }
            }
            Label("Your home screen updates when you leave the app.", Modifier.padding(top = 10.dp))
        }

        Card {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text("Local Reminders", color = c.ink, style = T.head); Label("On-device") }
            Fold(!notify) {
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(FieldShape).background(c.pink).padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text("Notifications are blocked, so reminders can't show.", Modifier.weight(1f), c.ink, style = T.label)
                    PillButton("Allow", height = 38.dp) { context.startActivity(Intent(Sys.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Sys.EXTRA_APP_PACKAGE, context.packageName)) }
                }
            }
            @Composable fun item(kind: Kind, title: String, every: String, note: String, r: Reminder, set: (Settings, Reminder) -> Settings) =
                ReminderRow(kind, title, "$every · ${clock(r.minute)}$note", r, st, { change -> vm.edit { cur -> set(cur, change(kind.reminder(cur)!!)) } }) { clockFor = it }
            item(Kind.PreShift, "Pre-Shift Spark", "Daily", "", s.preShift) { a, b -> a.copy(preShift = b) }
            HorizontalDivider(color = c.line)
            item(Kind.PostShift, "Post-Shift Log Reminder", "Daily", " (skips if logged)", s.postShift) { a, b -> a.copy(postShift = b) }
            HorizontalDivider(color = c.line)
            item(Kind.Weekly, "Weekly Showroom Recap", "Sunday", "", s.weekly) { a, b -> a.copy(weekly = b) }
            HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Milestone Pings", color = c.ink, style = T.strong); Text("25/50/75/100% · streaks · savings", color = c.sub, style = T.mono) }
                Toggle(s.milestones, "Milestone pings") { on -> vm.edit { it.copy(milestones = on) } }
            }
            Fold(s.milestones) {
                Column {
                    Caption("Celebrate Every")
                    val steps = listOf(1_000L, 5_000L, 10_000L, 25_000L)
                    Segments(steps.map { "₹${it / 1000}k" }, steps.indexOf(s.milestoneChunk).coerceAtLeast(0), 42.dp, true) { i -> vm.edit { it.copy(milestoneChunk = steps[i]) } }
                }
            }
        }

        Card {
            Text("Data Safety & Backup", color = c.ink, style = T.head)
            Text("Save shift history to Downloads via Android Storage Access Framework.", Modifier.padding(top = 4.dp, bottom = 14.dp), c.sub, style = T.body)
            val file = "ride-earn-${st.today}"
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                PillButton("Export JSON", Modifier.weight(1f), icon = L.drawable.lucide_ic_download) { json.launch("$file.json") }
                PillButton("Restore", Modifier.weight(1f), false, L.drawable.lucide_ic_rotate_ccw) { open.launch(arrayOf("*/*")) }
            }
            PillButton("Export CSV for spreadsheets", Modifier.fillMaxWidth().padding(top = 8.dp), false) { csv.launch("$file.csv") }
        }

        Row(Modifier.fillMaxWidth().clip(CardShape).background(c.accent).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Glyph(L.drawable.lucide_ic_battery_charging, null, tint = Black)
            Column(Modifier.weight(1f)) {
                Text("Battery Optimization", color = Black, style = T.head)
                Text(if (battery) "Unrestricted so shift alarms fire on time" else "Samsung may delay your alarms. Set the app to unrestricted.", color = Black.copy(alpha = .8f), style = T.label)
            }
            Box(
                Modifier.tap(CircleShape, Color.White, enabled = !battery) {
                    context.startActivity(Intent(Sys.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                }.padding(horizontal = 12.dp, vertical = 9.dp),
            ) { Text(if (battery) "Verified" else "Fix now", color = Black, style = T.label) }
        }

        Card {
            Text("Clear Data", color = c.ink, style = T.head)
            Text("Start fresh on this phone. Export a backup first if you might want it back.", Modifier.padding(top = 4.dp, bottom = 14.dp), c.sub, style = T.body)
            Row(
                Modifier.fillMaxWidth().tap(CircleShape, c.field, c.red.copy(alpha = .5f)) { clearing = true }.height(44.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) { Glyph(L.drawable.lucide_ic_trash_2, null, size = 16.dp, tint = c.red); Text("Clear all data", color = c.red, style = T.strong) }
        }
    }

    if (clearing) ClearDialog(st.byDay.size, { clearing = false }) { vm.clearAll(it) }
    clockFor?.let { ClockSheet(it.title, it.minute, { clockFor = null }, it.latest, it.save) }
    vm.pendingRestore?.let { b ->
        Ask(
            "Restore ${b.shifts.size} days?",
            "Days in the backup replace the same days here. Your other days stay." + if (b.settings != null) " Goal and settings are replaced too." else "",
            "Restore", false, { vm.pendingRestore = null }, onYes = vm::confirmRestore,
        )
    }
}

@Composable
private fun IconChoice(icon: AppIcon, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = C
    val pick = animateFloatAsState(if (on) 1f else 0f, M.spring(320f), label = "icon")
    val back = if (icon == AppIcon.Black) Color.Black else Color(0xFFFFE600)
    Row(
        modifier.semantics { selected = on }.tap(FieldShape, c.field, label = "Use the ${icon.name.lowercase()} icon", onClick = onClick)
            .drawBehind { val v = pick.value.coerceAtLeast(0f); if (v > .01f) drawOutline(FieldShape.createOutline(size, layoutDirection, this), c.ink, style = Stroke(3.dp.toPx() * v)) }
            .padding(8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Box(
            Modifier.graphicsLayer { val v = .92f + .08f * pick.value; scaleX = v; scaleY = v }.size(36.dp).background(back, RoundedCornerShape(12.dp))
                .border(1.dp, c.line, RoundedCornerShape(12.dp)), Alignment.Center,
        ) { Glyph(L.drawable.lucide_ic_motorbike, null, Modifier.graphicsLayer { rotationZ = -14f * pick.value * (1f - pick.value) * 4f }, 21.dp, if (icon == AppIcon.Black) Color.White else Black) }
        Text(icon.name, color = c.ink, style = T.strong)
    }
}

private class ClockAsk(val title: String, val minute: Int, val latest: Int?, val save: (Int) -> Unit)

@Composable private fun Title(text: String) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    val c = C
    Text(text, color = c.ink, style = T.head)
    Canvas(Modifier.size(11.dp)) { drawCircle(c.ink, style = Stroke(2.dp.toPx())) }
}
@Composable private fun Caption(text: String) = Label(text, Modifier.padding(top = 14.dp, bottom = 5.dp))
@Composable private fun Line() = HorizontalDivider(Modifier.padding(vertical = 12.dp), color = C.line)
@Composable private fun Money(value: Long, label: String, min: Long, onSave: (Long) -> Unit) =
    AutoField(value.toString(), label, prefix = "₹", number = true, valid = { (it.toLongOrNull() ?: -1) >= min }) { onSave(it.toLong()) }

@Composable private fun Fold(open: Boolean, content: @Composable () -> Unit) =
    AnimatedVisibility(open, enter = expandVertically(M.flat()) + fadeIn(M.flat()), exit = shrinkVertically(M.flat()) + fadeOut(M.flat())) { content() }

@Composable private fun TimeChip(minute: Int, onClick: () -> Unit) =
    Box(Modifier.tap(FieldShape, C.field, C.line, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)) { Rolling(clock(minute), T.monoMid, C.ink) }

@Composable
private fun ReminderRow(kind: Kind, title: String, sub: String, r: Reminder, st: Stats, change: ((Reminder) -> Reminder) -> Unit, pickTime: (ClockAsk) -> Unit) {
    val c = C; val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClickLabel = "Edit $title") { open = !open }) {
                Text(title, color = c.ink, style = T.strong); Text(sub, color = c.sub, style = T.mono)
            }
            Toggle(r.on, title) { on -> change { it.copy(on = on) } }
        }
        Fold(open) {
            Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
                AutoField(r.message, "$title message", style = T.body, singleLine = false, valid = { it.isNotBlank() }) { v -> change { it.copy(message = v) } }
                Label("Fills in: {left} {target} {streak} {week} {weekpct} {bike} {saved} {percent} {days}")
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    TimeChip(r.minute) { pickTime(ClockAsk(title, r.minute, null) { m -> change { it.copy(minute = m) } }) }
                    PillButton("Send a test", Modifier.weight(1f), false) { Reminders.show(context, kind, fill(r.message, st)) }
                }
            }
        }
    }
}

@Composable
private fun ClearDialog(days: Int, onClose: () -> Unit, onClear: (Boolean) -> Unit) {
    var everything by remember { mutableStateOf(false) }
    Ask(
        "Clear your data?",
        "This deletes $days logged ${if (days == 1) "day" else "days"}" + (if (everything) " and resets your goal, reminders and settings." else ". Your goal and settings stay.") + " Backup files you exported are not touched.",
        "Yes, clear", true, onClose, { Segments(listOf("Shifts only", "Everything"), if (everything) 1 else 0, 46.dp, true) { everything = it == 1 } },
    ) { onClear(everything) }
}

/** The "=" sheet: everything about how the app looks and moves. */
@Composable
fun LookSheet(vm: Vm, s: Settings) {
    val c = C
    Column(Modifier.fillMaxWidth()) {
        Text("Look & Feel", color = c.ink, style = T.screen)
        Caption("Theme")
        Segments(ThemeMode.entries.map { it.name }, s.theme.ordinal, 46.dp, true) { i -> vm.edit { it.copy(theme = ThemeMode.entries[i]) } }
        Caption("Accent")
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Accent.entries.forEach { a ->
                val color = Color(a.argb); val on = a == s.accent
                Column(Modifier.tap(FieldShape, label = "Use ${a.name}") { vm.edit { it.copy(accent = a) } }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(46.dp).border(2.dp, if (on) c.ink else Color.Transparent, CircleShape).padding(5.dp).background(color, CircleShape), Alignment.Center) {
                        if (on) Glyph(L.drawable.lucide_ic_check, "Selected", tint = Black)
                    }
                    Text(a.name, Modifier.padding(top = 4.dp), c.sub, style = T.label.copy(fontSize = T.label.fontSize * .88f), textAlign = TextAlign.Center)
                }
            }
        }
        Caption("Motion")
        Segments(MotionStyle.entries.map { it.name }, s.motion.ordinal, 46.dp, true) { i -> vm.edit { it.copy(motion = MotionStyle.entries[i]) } }
        Spacer(Modifier.height(10.dp))
        Option("Haptics", "Light ticks when you tap", s.haptics) { on -> vm.edit { it.copy(haptics = on) } }
        Option("Celebrations", "Coins on every save, a victory ride on a win", s.celebrate) { on -> vm.edit { it.copy(celebrate = on) } }
    }
}

@Composable
private fun Option(title: String, note: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, color = C.ink, style = T.strong); Label(note) }
    Toggle(on, title, set)
}
