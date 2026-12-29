package com.rideearn.re.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import com.rideearn.re.App
import com.rideearn.re.MainActivity
import com.rideearn.re.data.Reminder
import com.rideearn.re.data.Settings
import com.rideearn.re.logic.Stats
import com.rideearn.re.logic.fill
import com.rideearn.re.widget.GoalWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class Kind(val title: String, val channel: String) {
    PreShift("Time to ride", "Pre-shift spark"),
    PostShift("Log tonight's shift", "Post-shift log reminder"),
    Weekly("Your week on the road", "Weekly recap"),
    Milestone("Milestone reached", "Milestones");

    fun reminder(s: Settings): Reminder? = when (this) {
        PreShift -> s.preShift; PostShift -> s.postShift; Weekly -> s.weekly; Milestone -> null
    }
}

/** Next time [minute] comes around, strictly after [now]; on Sundays only when [weekly]. */
fun nextFire(now: LocalDateTime, minute: Int, weekly: Boolean): LocalDateTime {
    val at = now.toLocalDate().atTime(minute / 60, minute % 60)
    if (!weekly) return if (at > now) at else at.plusDays(1)
    val sunday = at.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    return if (sunday > now) sunday else sunday.plusWeeks(1)
}

object Reminders {
    private const val FIRE = "com.rideearn.re.FIRE"
    /** An alarm this late (phone was off, clock moved) is dropped instead of shown at the wrong time of day. */
    private const val STALE_MS = 2 * 60 * 60 * 1000L

    fun createChannels(c: Context) = Kind.entries.forEach {
        c.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(it.name, it.channel, NotificationManager.IMPORTANCE_HIGH))
    }

    fun scheduleAll(c: Context, s: Settings) = Kind.entries.forEach { schedule(c, s, it) }

    private fun schedule(c: Context, s: Settings, kind: Kind) {
        val r = kind.reminder(s) ?: return
        val alarms = c.getSystemService(AlarmManager::class.java)
        fun pending(at: Long) = PendingIntent.getBroadcast(
            c, kind.ordinal, Intent(c, ReminderReceiver::class.java).setAction(FIRE).putExtra("kind", kind.name).putExtra("at", at),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!r.on) { alarms.cancel(pending(0)); return }
        val at = nextFire(LocalDateTime.now(), r.minute, kind == Kind.Weekly).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(at))
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(at))
    }

    fun onFire(c: Context, intent: Intent, stats: Stats) {
        val kind = Kind.entries.find { it.name == intent.getStringExtra("kind") } ?: return
        val r = kind.reminder(stats.settings) ?: return
        if (!r.on || System.currentTimeMillis() - intent.getLongExtra("at", 0) > STALE_MS) return
        val logged = stats.byDay[stats.today]
        val skip = when (kind) {
            Kind.PreShift -> logged?.rest == true || stats.left == 0L
            Kind.PostShift -> logged != null
            else -> false
        }
        if (!skip) show(c, kind, fill(r.message, stats))
    }

    fun show(c: Context, kind: Kind, text: String, title: String = kind.title) {
        if (c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val b = NotificationCompat.Builder(c, kind.name)
            .setSmallIcon(com.composables.icons.lucide.R.drawable.lucide_ic_motorbike).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(0xFFD9A441.toInt()).setAutoCancel(true)
            .setContentIntent(open(c, log = kind == Kind.PostShift))
        if (kind == Kind.PostShift) b.addAction(0, "Log Now", open(c, log = true))
        c.getSystemService(NotificationManager::class.java).notify(kind.ordinal, b.build())
    }

    fun dismiss(c: Context, kind: Kind) = c.getSystemService(NotificationManager::class.java).cancel(kind.ordinal)

    private fun open(c: Context, log: Boolean) = PendingIntent.getActivity(
        c, if (log) 1 else 0, MainActivity.intent(c, log), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Fires reminders, and re-arms them after a reboot, an update or a clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val done = goAsync()
        app.scope.launch {
            try {
                val stats = app.repo.statsNow()
                if (intent.hasExtra("kind")) Reminders.onFire(app, intent, stats)
                Reminders.scheduleAll(app, stats.settings)
                GoalWidget().updateAll(app)
            } finally { done.finish() }
        }
    }
}
