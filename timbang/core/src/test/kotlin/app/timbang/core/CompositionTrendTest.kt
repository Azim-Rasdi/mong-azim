package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Invented numbers only. */
class CompositionTrendTest {
    private val today = LocalDate.of(2027, 3, 31)

    private fun r(daysAgo: Long, fat: Double?, lean: Double? = 60.0, muscle: Double? = null, visceral: Double? = null, water: Double? = null) =
        today.minusDays(daysAgo).let { d ->
            Reading(
                "$d", d.atTime(7, 0).toInstant(ZoneOffset.ofHours(8)).toEpochMilli(), 8 * 3600, "me", 90.0, null,
                Composition(null, fat, lean, null, water, visceral, null, muscle), HcStatus.NOT_SENT,
            )
        }

    @Test fun sevenDayAverageSkipsWeighInsWithoutComposition() {
        val points = DashboardStats.morning(listOf(r(0, 30.0), r(1, 31.0), r(2, null, lean = null), r(8, 40.0)))
        assertEquals(30.5, CompositionTrend.avg7(points, today, Metric.BODY_FAT)!!, 1e-9)
        assertNull(CompositionTrend.avg7(points, today, Metric.MUSCLE))
    }

    @Test fun rowsShowTheAverageAndItsMovementOverAWeekAndAMonth() {
        // body fat falls 0.1 a day for 40 days: the 7-day average falls 0.7 a week
        val points = DashboardStats.morning((0L..40L).map { r(it, 30.0 + 0.1 * it, lean = 60.0 + 0.01 * it, muscle = 35.0) })
        val rows = CompositionTrend.rows(points, today).associateBy { it.metric }
        val fat = rows.getValue(Metric.BODY_FAT)
        assertEquals(30.3, fat.avg7, 1e-9)
        assertEquals(-0.7, fat.weekChange!!, 1e-9)
        assertEquals(-3.0, fat.monthChange!!, 1e-9)
        assertEquals(-0.3, rows.getValue(Metric.LEAN).monthChange!!, 1e-9)
        assertEquals(0.0, rows.getValue(Metric.MUSCLE).weekChange!!, 1e-9)
        assertEquals(setOf(Metric.BODY_FAT, Metric.LEAN, Metric.MUSCLE), rows.keys) // no visceral/water data
    }

    @Test fun changeIsMissingWithoutReadingsBackThen() {
        val row = CompositionTrend.rows(DashboardStats.morning(listOf(r(0, 30.0), r(3, 30.4))), today).single { it.metric == Metric.BODY_FAT }
        assertNull(row.weekChange)
        assertNull(row.monthChange)
    }

    @Test fun nothingRecentMeansNoRow() {
        assertEquals(emptyList<MetricRow>(), CompositionTrend.rows(DashboardStats.morning(listOf(r(10, 30.0))), today))
    }

    @Test fun seriesGivesTheDailyValueAndItsSevenDayAverage() {
        val points = DashboardStats.morning(listOf(r(2, 31.0), r(1, null, lean = null), r(0, 29.0)))
        val s = CompositionTrend.series(points, today.minusDays(5), today, Metric.BODY_FAT)
        assertEquals(listOf(today.minusDays(2) to 31.0, today to 29.0), s.values)
        assertEquals(listOf(today.minusDays(2) to 31.0, today to 30.0), s.avg7)
    }
}
