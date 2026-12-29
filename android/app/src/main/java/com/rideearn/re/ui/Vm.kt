package com.rideearn.re.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rideearn.re.App
import com.rideearn.re.data.Backup
import com.rideearn.re.data.BackupCodec
import com.rideearn.re.data.Settings
import com.rideearn.re.data.Shift
import com.rideearn.re.logic.Stats
import com.rideearn.re.logic.milestones
import com.rideearn.re.logic.rupees
import com.rideearn.re.logic.shiftDate
import com.rideearn.re.notify.Kind
import com.rideearn.re.notify.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

class Toast(val text: String, val undo: (suspend () -> Unit)? = null)

class Vm(private val app: Application) : AndroidViewModel(app) {
    private val repo = (app as App).repo

    private val clock = flow { while (true) { emit(Unit); delay(15_000) } }
    private val today = combine(repo.settings, clock) { s, _ -> shiftDate(LocalDateTime.now(), s.cutoffMinute) }.distinctUntilChanged()
    val stats: StateFlow<Stats?> = combine(repo.shifts, repo.settings, today) { all, s, d -> Stats(all, s, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The opening ride plays once per launch, not on every return to Home. */
    var opened = false

    // The entry being typed. A null date means "the current shift", which rolls over by itself.
    var logDate by mutableStateOf<LocalDate?>(null); private set
    var replace by mutableStateOf(false); private set
    var gross by mutableStateOf("")
    var fuel by mutableStateOf("")

    var toast by mutableStateOf<Toast?>(null)
    var cheer by mutableStateOf<Cheer?>(null); private set
    var pendingRestore by mutableStateOf<Backup?>(null)

    fun edit(change: (Settings) -> Settings) { viewModelScope.launch { repo.edit(change) } }

    fun pickDate(date: LocalDate?, editing: Boolean = false) {
        val st = stats.value ?: return
        logDate = date?.takeIf { it != st.today }
        setMode(editing)
    }

    fun setMode(toReplace: Boolean) {
        val st = stats.value ?: return
        replace = toReplace
        val now = st.byDay[logDate ?: st.today]?.takeIf { toReplace && !it.rest }
        gross = now?.gross?.toString().orEmpty(); fuel = now?.fuel?.takeIf { it > 0 }?.toString().orEmpty()
    }

    /** What the day would look like if saved now. */
    fun draft(st: Stats): Shift {
        val day = logDate ?: st.today
        val old = st.byDay[day]
        val base = old?.takeIf { !replace && !it.rest }
        val keep = old?.takeIf { day != st.today && !it.rest }
        return Shift(
            day.toString(), (base?.gross ?: 0) + (gross.toLongOrNull() ?: 0), (base?.fuel ?: 0) + (fuel.toLongOrNull() ?: 0), false,
            keep?.target ?: st.settings.dailyTarget, keep?.savePct ?: st.settings.savePct,
        )
    }

    fun save() {
        val st = stats.value ?: return
        val new = draft(st)
        if (gross.isEmpty() && fuel.isEmpty()) return
        val old = st.byDay[new.day]
        val after = Stats(st.byDay.values.filter { it.date != new.date } + new, st.settings, st.today)
        val won = milestones(st, after)
        val hitNow = new.hit && old?.hit != true
        viewModelScope.launch {
            repo.put(new)
            Reminders.dismiss(app, Kind.PostShift)
            toast = Toast(won.firstOrNull()?.text ?: if (hitNow) "Target hit! ${rupees(new.net)} for the day." else "Saved. ${rupees(new.net)} net for the day.", restore(new.day, old))
            val gain = new.net - (old?.net ?: 0)
            if (st.settings.celebrate && gain > 0) {
                val top = won.firstOrNull()
                cheer = Cheer("+${rupees(gain)}", top?.badge ?: if (hitNow) "${new.net * 100 / new.target}%" else null, top?.caption ?: "of target")
            }
            // The banner would cover the celebration, so it waits for the end of it.
            if (st.settings.milestones && won.isNotEmpty()) (app as App).scope.launch {
                if (st.settings.celebrate) delay(4_000)
                Reminders.show(app, Kind.Milestone, won.joinToString("\n") { it.text })
            }
        }
        gross = ""; fuel = ""; replace = false; logDate = null
    }

    fun toggleRest() {
        val st = stats.value ?: return
        val day = logDate ?: st.today
        val old = st.byDay[day]
        if (old != null && !old.rest) { toast = Toast("This day already has ${rupees(old.net)} logged."); return }
        viewModelScope.launch {
            if (old == null) repo.put(Shift(day.toString(), rest = true, target = st.settings.dailyTarget)) else repo.delete(day)
            toast = Toast(if (old == null) "Rest day marked. Your streak is safe." else "Rest day removed.", restore(day, old))
        }
    }

    fun delete(shift: Shift) {
        viewModelScope.launch { repo.delete(shift.day); toast = Toast("Entry deleted.", restore(shift.day, shift)) }
    }

    /** Wipes the shifts, and with [everything] the goal and settings too. Undo stays available while the message shows. */
    fun clearAll(everything: Boolean) {
        val st = stats.value ?: return
        val shifts = st.byDay.values.toList(); val settings = st.settings
        viewModelScope.launch {
            repo.clearShifts()
            if (everything) repo.edit { Settings() }
            Kind.entries.forEach { Reminders.dismiss(app, it) }
            gross = ""; fuel = ""; replace = false; logDate = null
            toast = Toast(if (everything) "Everything cleared." else "All shifts cleared.") { repo.putAll(shifts); if (everything) repo.edit { settings } }
        }
    }

    private fun restore(day: LocalDate, old: Shift?): suspend () -> Unit = { if (old == null) repo.delete(day) else repo.put(old) }

    fun undo(t: Toast) { toast = null; viewModelScope.launch { t.undo?.invoke() } }

    fun export(uri: Uri, csv: Boolean) {
        val st = stats.value ?: return
        val shifts = st.byDay.values.sortedBy { it.date }
        viewModelScope.launch {
            val text = if (csv) BackupCodec.toCsv(shifts) else BackupCodec.toJson(st.settings, shifts)
            toast = runCatching {
                withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
            }.fold({ Toast("Exported ${shifts.size} days.") }, { Toast("Couldn't write that file. Try another folder.") })
        }
    }

    fun readBackup(uri: Uri) {
        val st = stats.value ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { BackupCodec.parse(app.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }, st.settings) }
            }.onSuccess { pendingRestore = it }.onFailure { toast = Toast((it as? IllegalArgumentException)?.message ?: "Couldn't read that file.") }
        }
    }

    fun confirmRestore() {
        val b = pendingRestore ?: return
        pendingRestore = null
        viewModelScope.launch {
            repo.putAll(b.shifts); b.settings?.let { s -> repo.edit { s } }
            toast = Toast("Restored ${b.shifts.size} days.")
        }
    }
}
