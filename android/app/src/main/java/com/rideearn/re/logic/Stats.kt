package com.rideearn.re.logic

import com.rideearn.re.data.Settings
import com.rideearn.re.data.Shift
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

/** Before the cutoff, a log still belongs to last night's shift. */
fun shiftDate(now: LocalDateTime, cutoffMinute: Int): LocalDate =
    if (now.hour * 60 + now.minute < cutoffMinute) now.toLocalDate().minusDays(1) else now.toLocalDate()

/** Indian digit grouping: 1,44,000 */
fun grouped(n: Long): String {
    val s = abs(n).toString()
    val head = s.dropLast(3)
    val out = if (head.isEmpty()) s else head.reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3)
    return if (n < 0) "−$out" else out
}

fun rupees(n: Long): String = if (n < 0) "−₹${grouped(-n)}" else "₹${grouped(n)}"

class Stats(all: List<Shift>, val settings: Settings, val today: LocalDate) {
    val byDay: Map<LocalDate, Shift> = all.associateBy { it.day }

    val saved: Long = settings.alreadySaved + all.sumOf { it.saved }
    val left: Long = (settings.price - saved).coerceAtLeast(0)
    val progress: Float = if (settings.price <= 0) 0f else (saved.toFloat() / settings.price).coerceIn(0f, 1f)
    /** Rounds down, so 100% only shows once the bike is really paid for. */
    val percent: Int = if (settings.price <= 0) 0 else (saved * 100 / settings.price).coerceIn(0, 100).toInt()

    /** Consecutive worked days up to today. Rest days neither add to it nor break it; an unlogged today doesn't break it yet. */
    val streak: Int = run {
        var day = if (byDay[today] == null) today.minusDays(1) else today
        var n = 0
        while (true) {
            val s = byDay[day] ?: break
            if (!s.rest) n++
            day = day.minusDays(1)
        }
        n
    }

    private val hasHistory = all.any { !it.rest && it.day <= today && it.day > today.minusDays(settings.paceDays.toLong()) }

    /**
     * Rupees toward the bike per day, over the recent days that were logged (rest days included, as zero).
     * Days with no entry are unknown, not zero. Until there are [SETTLED] logged days the daily target
     * stands in for the missing ones, so one odd entry can't throw the date off by years.
     */
    val pace: Double = run {
        val target = settings.dailyTarget * settings.savePct / 100.0
        val recent = byDay.values.filter { it.day <= today && it.day > today.minusDays(settings.paceDays.toLong()) }
        if (!hasHistory) return@run target
        val missing = (SETTLED - recent.size).coerceAtLeast(0)
        (recent.sumOf { it.saved } + target * missing) / (recent.size + missing)
    }
    /** True until there are shifts to measure, while [pace] is just the daily target. */
    val paceIsTarget: Boolean = !hasHistory

    /** Null when the current pace never gets there. */
    val daysToGo: Long? = when {
        left == 0L -> 0
        pace <= 0.0 -> null
        else -> ceil(left / pace).toLong().takeIf { it < 36_500 }
    }

    fun range(from: LocalDate, to: LocalDate) = byDay.values.filter { it.day in from..to }

    fun weekSaved(): Long = range(monday(today), today).sumOf { it.saved }
}

fun monday(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

enum class Period { Week, Month, Year }

data class Bar(val label: String, val value: Long, val from: LocalDate, val to: LocalDate)

data class Summary(
    val from: LocalDate, val to: LocalDate, val total: Long, val saved: Long, val average: Long,
    val best: Shift?, val active: Int, val elapsed: Int, val bars: List<Bar>,
)

fun Stats.summary(period: Period, anchor: LocalDate): Summary {
    val month = YearMonth.from(anchor)
    val (from, to) = when (period) {
        Period.Week -> monday(anchor).let { it to it.plusDays(6) }
        Period.Month -> month.atDay(1) to month.atEndOfMonth()
        Period.Year -> LocalDate.of(anchor.year, 1, 1) to LocalDate.of(anchor.year, 12, 31)
    }
    val worked = range(from, to).filter { !it.rest }
    val total = worked.sumOf { it.net }
    fun bar(label: String, a: LocalDate, b: LocalDate) = Bar(label, worked.filter { it.day in a..b }.sumOf { it.net }, a, b)
    val bars = when (period) {
        Period.Week -> (0L..6L).map { val d = from.plusDays(it); bar(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), d, d) }
        Period.Month -> (0 until (month.lengthOfMonth() + 6) / 7).map {
            val a = from.plusDays(it * 7L); bar("W${it + 1}", a, minOf(a.plusDays(6), to))
        }
        Period.Year -> (1..12).map { val m = YearMonth.of(anchor.year, it); bar(m.month.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), m.atDay(1), m.atEndOfMonth()) }
    }
    val end = minOf(to, today)
    return Summary(
        from, to, total, worked.sumOf { it.saved }, if (worked.isEmpty()) 0 else total / worked.size,
        worked.maxByOrNull { it.net }, worked.size,
        if (end < from) 0 else (ChronoUnit.DAYS.between(from, end) + 1).toInt(), bars,
    )
}

/** What a save just unlocked, biggest first. */
data class Milestone(val text: String, val badge: String, val caption: String)

fun milestones(before: Stats, after: Stats): List<Milestone> = buildList {
    val s = after.settings
    listOf(100, 75, 50, 25).firstOrNull { before.percent < it && after.percent >= it }?.let {
        add(Milestone(if (it == 100) "The ${s.bikeShort} is fully funded. Go get your bike!" else "$it% of the ${s.bikeShort} is yours. ${rupees(after.left)} to go.", "$it%", if (it == 100) "it's yours" else "of the bike"))
    }
    STREAKS.lastOrNull { before.streak < it && after.streak >= it }?.let { add(Milestone("$it-day streak! You keep showing up.", "$it", "day streak")) }
    val chunk = s.milestoneChunk
    if (chunk > 0 && after.saved > 0 && after.saved / chunk > before.saved.coerceAtLeast(0) / chunk) {
        rupees(after.saved / chunk * chunk).let { add(Milestone("$it saved for the bike.", it, "saved")) }
    }
}

private const val SETTLED = 7
private val STREAKS = listOf(7, 14, 30, 60, 100, 200, 365)

/** Fills {left}, {target}, {streak}, {week}, {weekpct}, {bike}, {saved}, {percent}, {days}. */
fun fill(message: String, stats: Stats): String {
    val s = stats.settings
    val text = if (message == Settings.POST_DEFAULT && stats.streak == 0) "Shift wrapped? Log tonight's ride and start a new streak." else message
    val week = stats.weekSaved()
    val weekPct = if (s.price > 0) week * 100.0 / s.price else 0.0
    return mapOf(
        "left" to rupees(stats.left), "target" to rupees(s.dailyTarget), "streak" to stats.streak.toString(),
        "week" to rupees(week), "weekpct" to String.format(Locale.ENGLISH, "%.1f%%", weekPct), "bike" to s.bikeShort,
        "saved" to rupees(stats.saved), "percent" to "${stats.percent}%", "days" to (stats.daysToGo?.toString() ?: "—"),
    ).entries.fold(text) { t, (k, v) -> t.replace("{$k}", v) }
}
