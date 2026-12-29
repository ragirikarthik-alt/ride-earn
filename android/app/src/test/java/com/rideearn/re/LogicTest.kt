package com.rideearn.re

import com.rideearn.re.data.BackupCodec
import com.rideearn.re.data.Settings
import com.rideearn.re.data.Shift
import com.rideearn.re.logic.*
import com.rideearn.re.notify.nextFire
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class LogicTest {
    private val s = Settings()
    private val today = LocalDate.of(2026, 12, 27) // a Sunday
    private fun day(back: Long, net: Long = 1350, rest: Boolean = false) =
        Shift(today.minusDays(back).toString(), if (rest) 0 else net, 0, rest, 1200, 100)
    private fun stats(vararg d: Shift, set: Settings = s) = Stats(d.toList(), set, today)

    @Test fun lateNightBelongsToYesterday() {
        assertEquals(today.minusDays(1), shiftDate(today.atTime(5, 59), 360))
        assertEquals(today, shiftDate(today.atTime(6, 0), 360))
        assertEquals(today, shiftDate(today.atTime(0, 0), 0))
    }

    @Test fun indianGrouping() {
        assertEquals("₹0", rupees(0)); assertEquals("₹950", rupees(950)); assertEquals("₹1,200", rupees(1200))
        assertEquals("₹1,44,000", rupees(144000)); assertEquals("₹1,00,00,000", rupees(10000000)); assertEquals("−₹1,200", rupees(-1200))
    }

    @Test fun streakSkipsRestAndForgivesToday() {
        assertEquals(3, stats(day(1), day(2), day(3, rest = true), day(4)).streak)
        assertEquals(1, stats(day(0), day(2)).streak)
        assertEquals(0, stats(day(2)).streak)
        assertEquals(0, stats().streak)
    }

    @Test fun mockupNumbers() {
        val st = stats(*(1L..30L).map { day(it) }.toTypedArray(), set = s.copy(alreadySaved = 144000 - 30 * 1350))
        assertEquals(144000, st.saved); assertEquals(64, st.percent); assertEquals(81000, st.left); assertEquals(60L, st.daysToGo)
    }

    @Test fun paceEdges() {
        assertTrue(stats().paceIsTarget); assertEquals(188L, stats().daysToGo)
        assertNull(stats(*(0L..6L).map { day(it, net = -100) }.toTypedArray()).daysToGo)
        assertEquals(0L, stats(set = s.copy(alreadySaved = 300000)).daysToGo)
        // rest days count, days never logged don't, and the target fills in up to a week
        assertEquals((1350 + 5 * 1200) / 7.0, stats(day(1, rest = true), day(2)).pace, 0.01)
        assertEquals((1350 * 6) / 7.0, stats(*(1L..6L).map { day(it * 3) }.toTypedArray(), day(0, rest = true)).pace, 0.01)
        // a fuel-only day plus one shift weeks ago must not push the date out by years
        assertEquals(215L, stats(day(0, net = -200), day(17, net = 1500)).daysToGo)
    }

    @Test fun splitKeepsHistory() {
        val old = day(1, 1000); val new = day(0, 1000).copy(savePct = 50)
        assertEquals(1500, stats(old, new).saved)
    }

    @Test fun summaries() {
        val st = stats(day(0, 2000), day(1, 1000), day(2, rest = true))
        val m = st.summary(Period.Month, today)
        assertEquals(3000, m.total); assertEquals(1500, m.average); assertEquals(2, m.active); assertEquals(27, m.elapsed)
        assertEquals(5, m.bars.size); assertEquals(3000, m.bars.sumOf { it.value })
        val w = st.summary(Period.Week, today)
        assertEquals(7, w.bars.size); assertEquals(2000, w.bars.last().value); assertEquals("Mon", w.bars.first().label)
        assertEquals(3000, st.summary(Period.Year, today).bars[11].value)
        assertEquals(4, stats().summary(Period.Month, LocalDate.of(2026, 2, 5)).bars.size)
    }

    @Test fun milestonesOnlyOnCrossing() {
        val a = stats(set = s.copy(alreadySaved = 56000)); val b = stats(day(0, 1000), set = s.copy(alreadySaved = 56000))
        assertTrue(milestones(a, b).first().text.startsWith("25%"))
        assertTrue(milestones(b, b).isEmpty())
        val six = (1L..6L).map { day(it, 10) }.toTypedArray()
        assertEquals(listOf("7-day streak! You keep showing up."), milestones(stats(*six), stats(*six, day(0, 10))).map { it.text })
    }

    @Test fun backupRoundTrip() {
        val shifts = listOf(day(0), day(1, rest = true), day(2).copy(fuel = 120, savePct = 70))
        val json = BackupCodec.parse(BackupCodec.toJson(s.copy(bike = "Himalayan"), shifts), s)
        assertEquals(shifts, json.shifts); assertEquals("Himalayan", json.settings?.bike)
        assertEquals(shifts, BackupCodec.parse(BackupCodec.toCsv(shifts), s).shifts)
        listOf("hello", "{}", "date,gross\n2026-13-01,5", "date,gross\n2026-12-01,abc").forEach { bad ->
            assertThrows(bad, IllegalArgumentException::class.java) { BackupCodec.parse(bad, s) }
        }
    }

    @Test fun alarmTimes() {
        val now = LocalDateTime.of(2026, 12, 27, 14, 0)
        assertEquals(now.plusWeeks(1), nextFire(now, 14 * 60, true))
        assertEquals(now.plusMinutes(1), nextFire(now, 14 * 60 + 1, true))
        assertEquals(now.toLocalDate().plusDays(1).atTime(1, 30), nextFire(now, 90, false))
    }

    @Test fun messages() {
        assertTrue(fill(s.postShift.message, stats()).contains("start a new streak"))
        assertEquals("₹2,25,000 for Classic 350", fill("{left} for {bike}", stats()))
    }
}
