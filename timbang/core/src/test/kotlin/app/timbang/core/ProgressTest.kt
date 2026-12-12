package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.ZoneId

/** Invented numbers only. */
class ProgressTest {
    private val today = LocalDate.of(2027, 3, 31)
    private val offset = ZoneOffset.ofHours(8)

    private fun r(date: LocalDate, kg: Double, fat: Double? = null, lean: Double? = null, person: String = "me") = Reading(
        "$date-$kg", date.atTime(7, 0).toInstant(offset).toEpochMilli(), 8 * 3600, person, kg, null,
        Composition(null, fat, lean, null, null, null, null), HcStatus.NOT_SENT,
    )

    /** Daily weigh-ins for [days] days ending today, falling [perDay] kg a day from [startKg]. */
    private fun falling(days: Int, startKg: Double, perDay: Double) =
        (0 until days).map { i -> r(today.minusDays((days - 1 - i).toLong()), startKg - perDay * i) }

    private val goal = Goal(LocalDate.of(2027, 1, 1), 100.0, 85.0, LocalDate.of(2027, 12, 31))

    // --- 1. predicted goal date

    @Test fun forecastExtrapolatesTheSevenDayAverage() {
        val points = DashboardStats.morning(falling(28, 95.0, 0.1)) // -0.7 kg/week, ~92.6 kg avg today
        val f = Progress.forecast(points, goal, today)!!
        assertEquals(-0.7, f.kgPerWeek, 0.01)
        // (avg7 today - 85) / 0.1 per day
        val avg = DashboardStats.avg7(points, today)!!
        val expected = today.plusDays(Math.ceil((avg - 85.0) / 0.1).toLong())
        assertTrue(kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(expected, f.date)) <= 1, "${f.date} vs $expected")
        assertFalse(f.beyondHorizon)
    }

    @Test fun noForecastWithLessThanTwoWeeksOfData() {
        assertNull(Progress.forecast(DashboardStats.morning(falling(10, 95.0, 0.1)), goal, today))
    }

    @Test fun movingAwayFromTheGoalHasNoDate() {
        val f = Progress.forecast(DashboardStats.morning(falling(28, 90.0, -0.05)), goal, today)!!
        assertNull(f.date)
        assertTrue(f.kgPerWeek > 0)
        assertFalse(f.beyondHorizon)
    }

    @Test fun slowPaceIsReportedAsBeyondSixMonths() {
        val f = Progress.forecast(DashboardStats.morning(falling(28, 95.0, 0.01)), goal, today)!!
        assertNull(f.date)
        assertTrue(f.beyondHorizon)
    }

    @Test fun goalAlreadyReachedHasNoForecast() {
        assertNull(Progress.forecast(DashboardStats.morning(falling(28, 84.0, 0.05)), goal, today))
    }

    // --- 2. milestones

    @Test fun goalIsSplitIntoTenMilestones() {
        val m = Progress.milestones(goal, 95.2) // 4.8 of 15 kg = 3 full steps of 1.5 kg
        assertEquals(3, m.done)
        assertEquals(10, m.total)
        assertEquals(94.0, m.nextKg!!, 1e-9) // the 4th step: 100 - 4 × 1.5
    }

    @Test fun milestonesStayInRange() {
        assertEquals(0, Progress.milestones(goal, 101.0).done)
        val all = Progress.milestones(goal, 84.0)
        assertEquals(10, all.done)
        assertNull(all.nextKg)
    }

    @Test fun gainGoalsCountUp() {
        val gain = Goal(LocalDate.of(2027, 1, 1), 60.0, 70.0, LocalDate.of(2027, 12, 31))
        assertEquals(5, Progress.milestones(gain, 65.0).done)
    }

    // --- 3. fat or muscle

    @Test fun bodyChangeComparesTheFirstAndLastWeekOfTheMonth() {
        val start = listOf(0, 1, 2).map { r(today.minusDays(29L - it), 95.0, fat = 30.0, lean = 63.0) }
        val end = listOf(0, 1, 2).map { r(today.minusDays(it.toLong()), 93.0, fat = 29.0, lean = 62.8) }
        val c = Progress.bodyChange(DashboardStats.morning(start + end), today)!!
        assertEquals(-2.0, c.weightKg, 1e-9)
        assertEquals(93.0 * 0.29 - 95.0 * 0.30, c.fatKg, 1e-9)
        assertEquals(-0.2, c.leanKg, 1e-9)
        assertEquals(29, c.days)
        assertTrue(c.leanHolding)
    }

    @Test fun losingMoreThanHalfAKiloOfLeanIsFlagged() {
        val start = listOf(r(today.minusDays(20), 95.0, 30.0, 63.0))
        val end = listOf(r(today, 93.0, 30.0, 62.0))
        assertFalse(Progress.bodyChange(DashboardStats.morning(start + end), today)!!.leanHolding)
    }

    @Test fun bodyChangeNeedsTwoWeeksOfCompositionAndARecentReading() {
        val short = listOf(r(today.minusDays(10), 95.0, 30.0, 63.0), r(today, 94.0, 30.0, 63.0))
        assertNull(Progress.bodyChange(DashboardStats.morning(short), today))
        val stale = listOf(r(today.minusDays(29), 95.0, 30.0, 63.0), r(today.minusDays(10), 94.0, 30.0, 63.0))
        assertNull(Progress.bodyChange(DashboardStats.morning(stale), today))
        val noComposition = listOf(r(today.minusDays(29), 95.0), r(today, 94.0))
        assertNull(Progress.bodyChange(DashboardStats.morning(noComposition), today))
    }

    // --- 4. weigh-in reminder

    @Test fun remindsOnlyWhenThePersonHasNotWeighedToday() {
        val readings = listOf(r(today.minusDays(1), 90.0), r(today, 55.0, person = "kid"))
        assertTrue(Reminder.shouldRemind(readings, "me", today))
        assertFalse(Reminder.shouldRemind(readings + r(today, 90.0), "me", today))
        assertFalse(Reminder.shouldRemind(readings, "kid", today))
    }

    @Test fun nextReminderIsTodayIfStillAheadOtherwiseTomorrow() {
        val zone = ZoneId.of("Asia/Kuala_Lumpur")
        val at = LocalTime.of(9, 0)
        val morning = ZonedDateTime.of(2027, 3, 31, 7, 30, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2027, 3, 31, 9, 0, 0, 0, zone), Reminder.next(morning, at))
        val later = ZonedDateTime.of(2027, 3, 31, 9, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2027, 4, 1, 9, 0, 0, 0, zone), Reminder.next(later, at))
    }
}
