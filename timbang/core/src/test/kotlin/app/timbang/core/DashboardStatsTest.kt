package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

/** Invented series: 100.0 kg on 2026-12-07, falling 0.1 kg a day; goal 85.0 kg by 2027-06-01. */
class DashboardStatsTest {
    private val plus8 = ZoneOffset.ofHours(8)
    private val start = LocalDate.of(2026, 12, 7)
    private val goal = Goal(start, 100.0, 85.0, LocalDate.of(2027, 6, 1))
    private val today = LocalDate.of(2027, 1, 20) // day 44
    private val tol = 1e-6

    private fun reading(at: LocalDateTime, kg: Double, offset: ZoneOffset = plus8, fat: Double? = 30.0, lean: Double? = 60.0) =
        Reading(
            id = "$at-$kg", timeMillis = at.toInstant(offset).toEpochMilli(), zoneOffsetSeconds = offset.totalSeconds,
            personId = "p", weightKg = kg, impedance = 500,
            composition = Composition(null, fat, lean, null, null, null, null), hcStatus = HcStatus.WRITTEN,
        )

    /** Mornings at 07:00 every day to [today]; an evening reading 1 kg heavier on even days. */
    private val readings: List<Reading> = (0..44).flatMap { d ->
        val date = start.plusDays(d.toLong())
        val kg = 100.0 - 0.1 * d
        val morning = reading(date.atTime(7, 0), kg)
        if (d % 2 == 0) listOf(reading(date.atTime(20, 0), kg + 1, fat = 40.0, lean = 50.0), morning) else listOf(morning)
    }
    private val points = DashboardStats.morning(readings)

    @Test fun morningTakesFirstOfDay() {
        assertEquals(45, points.size)
        assertEquals(start, points.first().date)
        assertEquals(100.0, points.first().reading.weightKg, tol)
        assertTrue(points.zipWithNext().all { (a, b) -> a.date < b.date })
    }

    @Test fun morningUsesLocalDate() {
        val lateUtc = reading(LocalDateTime.of(2026, 12, 8, 17, 0), 99.0, offset = ZoneOffset.UTC)
        val sameInstantPlus8 = lateUtc.copy(zoneOffsetSeconds = 8 * 3600)
        assertEquals(LocalDate.of(2026, 12, 8), DashboardStats.morning(listOf(lateUtc)).single().date)
        assertEquals(LocalDate.of(2026, 12, 9), DashboardStats.morning(listOf(sameInstantPlus8)).single().date)
    }

    @Test fun avg7Window() {
        assertEquals(95.9, DashboardStats.avg7(points, today)!!, tol)       // days 38..44
        assertEquals(99.8, DashboardStats.avg7(points, start.plusDays(4))!!, tol) // days 0..4 only
        assertNull(DashboardStats.avg7(points, start.minusDays(1)))
    }

    @Test fun weeklyRateIsDifferenceOfAverages() {
        val h = DashboardStats.headline(points, today)
        assertEquals(95.9, h.avg7!!, tol)
        assertEquals(95.6, h.latestKg!!, tol)
        assertEquals(-0.7, h.weeklyRate!!, tol)
    }

    @Test fun goalPathEndpoints() {
        assertEquals(100.0, DashboardStats.goalPathKg(goal, start), tol)
        assertEquals(85.0, DashboardStats.goalPathKg(goal, goal.goalDate), tol)
        assertEquals(85.0, DashboardStats.goalPathKg(goal, goal.goalDate.plusDays(30)), tol)
        assertEquals(96.25, DashboardStats.goalPathKg(goal, today), tol) // 44 of 176 days
    }

    @Test fun goalStatusValues() {
        val g = DashboardStats.goal(goal, points, today)!!
        assertEquals(10.9, g.toGoKg, tol)
        assertEquals(10.9 / (132.0 / 7), g.neededKgPerWeek!!, tol)
        assertEquals(-0.35, g.behindKg, tol)
        assertEquals(4.1 / 15, g.pctDone, tol)
    }

    @Test fun monthlyRowsNewestFirstWithSoFar() {
        val rows = DashboardStats.monthly(points, goal, today)
        assertEquals(listOf(YearMonth.of(2027, 1), YearMonth.of(2026, 12)), rows.map { it.month })
        val jan = rows[0]
        assertEquals(96.55, jan.avgKg, tol)
        assertEquals(-2.0, jan.changeKg!!, tol)
        assertEquals(96.25, jan.targetKg!!, tol)
        assertEquals(true, jan.onTarget)
        assertEquals(30.0, jan.avgFatPct!!, tol)
        assertEquals(60.0, jan.avgLeanKg!!, tol)
        assertEquals(20, jan.daysWeighed)
        assertEquals(31, jan.daysInMonth)
        assertTrue(jan.soFar)
        val dec = rows[1]
        assertEquals(98.8, dec.avgKg, tol)
        assertEquals(-2.1, dec.changeKg!!, tol)
        assertEquals(100.0 - 15.0 * 24 / 176, dec.targetKg!!, tol)
        assertEquals(true, dec.onTarget)
        assertEquals(false, dec.soFar)
    }

    @Test fun monthlyStartMonthCountsFromGoalStart() {
        val dec = DashboardStats.monthly(points, goal, today).last()
        assertEquals(25, dec.daysWeighed)
        assertEquals(25, dec.daysInMonth)
    }

    @Test fun monthlyWithoutGoalHasNoTargets() {
        val dec = DashboardStats.monthly(points, null, today).last()
        assertNull(dec.targetKg); assertNull(dec.onTarget); assertNull(dec.changeKg)
        assertEquals(31, dec.daysInMonth)
    }

    @Test fun emptyReadingsGiveNulls() {
        val empty = DashboardStats.morning(emptyList())
        val h = DashboardStats.headline(empty, today)
        assertNull(h.avg7); assertNull(h.latestKg); assertNull(h.weeklyRate)
        assertNull(DashboardStats.goal(goal, empty, today))
        assertTrue(DashboardStats.monthly(empty, goal, today).isEmpty())
    }
}
