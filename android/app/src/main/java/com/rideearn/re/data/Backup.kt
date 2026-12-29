package com.rideearn.re.data

import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class Backup(val app: String = "RE Ride & Earn", val version: Int = 1, val settings: Settings? = null, val shifts: List<Shift>)

object BackupCodec {
    private const val HEADER = "date,gross,fuel,net,rest,target,save_pct"

    fun toJson(settings: Settings, shifts: List<Shift>) = AppJson.encodeToString(Backup.serializer(), Backup(settings = settings, shifts = shifts))

    fun toCsv(shifts: List<Shift>) = buildString {
        appendLine(HEADER)
        shifts.forEach { appendLine("${it.date},${it.gross},${it.fuel},${it.net},${if (it.rest) 1 else 0},${it.target},${it.savePct}") }
    }

    /** Reads either format. Throws [IllegalArgumentException] with a readable reason; never returns a partial file. */
    fun parse(text: String, defaults: Settings): Backup {
        val body = text.removePrefix("\uFEFF").trim()
        val backup = if (body.startsWith("{")) {
            runCatching { AppJson.decodeFromString(Backup.serializer(), body) }.getOrElse { throw IllegalArgumentException("This isn't a Ride & Earn backup") }
        } else fromCsv(body, defaults)
        backup.shifts.forEach {
            requireNotNull(runCatching { LocalDate.parse(it.date) }.getOrNull()) { "Bad date: ${it.date}" }
            require(it.gross >= 0 && it.fuel >= 0 && it.savePct in 0..100) { "Bad amounts on ${it.date}" }
        }
        return backup
    }

    private fun fromCsv(body: String, defaults: Settings): Backup {
        val lines = body.lines().filter { it.isNotBlank() }
        val head = lines.firstOrNull()?.lowercase()?.split(',')?.map { it.trim() }.orEmpty()
        val date = head.indexOf("date"); val gross = head.indexOf("gross")
        require(date >= 0 && gross >= 0) { "This isn't a Ride & Earn backup" }
        return Backup(shifts = lines.drop(1).mapIndexed { i, line ->
            val cells = line.split(',').map { it.trim() }
            fun num(name: String, fallback: Long): Long {
                val raw = cells.getOrNull(head.indexOf(name)).orEmpty()
                return if (raw.isEmpty()) fallback else requireNotNull(raw.toLongOrNull()) { "Bad $name on line ${i + 2}" }
            }
            Shift(
                cells.getOrNull(date).orEmpty(), num("gross", 0), num("fuel", 0), num("rest", 0) == 1L,
                num("target", defaults.dailyTarget), num("save_pct", defaults.savePct.toLong()).toInt(),
            )
        })
    }
}
