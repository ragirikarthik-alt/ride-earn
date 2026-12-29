package com.rideearn.re.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * One record per shift date. Amounts are whole rupees.
 * [target] and [savePct] are the values in force when the shift was logged, so changing a setting
 * later never rewrites history.
 */
@Serializable
@Entity(tableName = "shifts")
data class Shift(
    @PrimaryKey val date: String,
    val gross: Long = 0,
    val fuel: Long = 0,
    val rest: Boolean = false,
    val target: Long = 0,
    val savePct: Int = 100,
) {
    val day: LocalDate get() = LocalDate.parse(date)
    val net: Long get() = gross - fuel
    /** What this shift puts toward the bike. */
    val saved: Long get() = net * savePct / 100
    val hit: Boolean get() = !rest && target > 0 && net >= target
}

@Serializable enum class ThemeMode { System, Light, Dark }

@Serializable enum class Accent(val argb: Long) {
    Sunflower(0xFFFFE600), Brass(0xFFD9A441), Halcyon(0xFF7FD1AE), Redditch(0xFFFF7A59), Sky(0xFF8CC8FF)
}

@Serializable enum class MotionStyle(val stiffness: Float, val damping: Float) {
    Calm(0.45f, 1f), Smooth(1f, 0.86f), Bouncy(1.15f, 0.58f), Off(0f, 1f)
}

/** [alias] is the launcher entry in the manifest that carries this icon. */
@Serializable enum class AppIcon(val alias: String) { Black("IconBlack"), Yellow("IconYellow") }

/** [minute] is minutes after midnight. */
@Serializable data class Reminder(val on: Boolean = true, val minute: Int, val message: String)

@Serializable
data class Settings(
    val bike: String = "Classic 350 — Halcyon Black",
    val price: Long = 225_000,
    val alreadySaved: Long = 0,
    val dailyTarget: Long = 1_200,
    val cutoffMinute: Int = 6 * 60,
    val split: Boolean = false,
    val splitPct: Int = 70,
    /** How many recent days the "Days to Go" estimate looks at. */
    val paceDays: Int = 30,
    val chips: List<Long> = listOf(100, 200, 500),
    val theme: ThemeMode = ThemeMode.System,
    val accent: Accent = Accent.Sunflower,
    val motion: MotionStyle = MotionStyle.Smooth,
    val icon: AppIcon = AppIcon.Black,
    val haptics: Boolean = true,
    val celebrate: Boolean = true,
    val preShift: Reminder = Reminder(minute = 17 * 60 + 30, message = "You're {left} away from the {bike}. Let's knock out {target} tonight."),
    val postShift: Reminder = Reminder(minute = 60 + 30, message = POST_DEFAULT),
    val weekly: Reminder = Reminder(minute = 14 * 60, message = "This week: {week} added toward the bike. That's {weekpct} closer to the showroom."),
    val milestones: Boolean = true,
    val milestoneChunk: Long = 5_000,
) {
    val savePct: Int get() = if (split) splitPct else 100
    /** "Classic 350 — Halcyon Black" → "Classic 350" */
    val bikeShort: String get() = bike.split("—", " - ").first().trim().ifEmpty { "Royal Enfield" }

    companion object { const val POST_DEFAULT = "Shift wrapped? Log tonight's ride to keep your {streak}-day streak alive." }
}
