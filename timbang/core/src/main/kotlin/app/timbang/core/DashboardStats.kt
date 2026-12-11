package app.timbang.core

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

data class DayPoint(val date: LocalDate, val reading: Reading)

data class Headline(val avg7: Double?, val latestKg: Double?, val weeklyRate: Double?)

/** [behindKg] > 0 means heavier than the goal path; [neededKgPerWeek] is null once the goal date has passed. */
data class GoalStatus(val toGoKg: Double, val neededKgPerWeek: Double?, val behindKg: Double, val pctDone: Double)

data class MonthRow(
    val month: YearMonth,
    val avgKg: Double,
    val changeKg: Double?,
    val targetKg: Double?,
    val onTarget: Boolean?,
    val avgFatPct: Double?,
    val avgLeanKg: Double?,
    val daysWeighed: Int,
    val daysInMonth: Int,
    val soFar: Boolean,
)

object DashboardStats {

    fun localDate(r: Reading): LocalDate =
        Instant.ofEpochMilli(r.timeMillis).atOffset(ZoneOffset.ofTotalSeconds(r.zoneOffsetSeconds)).toLocalDate()

    /** The first reading of each local day, oldest day first. */
    fun morning(readings: List<Reading>): List<DayPoint> =
        readings.groupBy(::localDate)
            .map { (date, rs) -> DayPoint(date, rs.minBy { it.timeMillis }) }
            .sortedBy { it.date }

    /** Mean morning weight over the 7 days ending on [on]. */
    fun avg7(points: List<DayPoint>, on: LocalDate): Double? {
        val from = on.minusDays(6)
        return points.filter { it.date in from..on }.map { it.reading.weightKg }.averageOrNull()
    }

    fun headline(points: List<DayPoint>, today: LocalDate): Headline {
        val now = avg7(points, today)
        val before = avg7(points, today.minusDays(7))
        return Headline(
            avg7 = now,
            latestKg = points.lastOrNull { it.date <= today }?.reading?.weightKg,
            weeklyRate = if (now != null && before != null) now - before else null,
        )
    }

    /** Straight line from start to goal; [Goal.goalKg] after the goal date. */
    fun goalPathKg(goal: Goal, date: LocalDate): Double {
        val total = ChronoUnit.DAYS.between(goal.startDate, goal.goalDate).toDouble()
        val done = ChronoUnit.DAYS.between(goal.startDate, date).toDouble()
        if (total <= 0 || done >= total) return goal.goalKg
        if (done <= 0) return goal.startKg
        return goal.startKg + (goal.goalKg - goal.startKg) * done / total
    }

    fun goal(goal: Goal, points: List<DayPoint>, today: LocalDate): GoalStatus? {
        val avg = avg7(points, today) ?: return null
        val toGo = avg - goal.goalKg
        val weeksLeft = ChronoUnit.DAYS.between(today, goal.goalDate) / 7.0
        val span = goal.startKg - goal.goalKg
        return GoalStatus(
            toGoKg = toGo,
            neededKgPerWeek = if (weeksLeft > 0) toGo / weeksLeft else null,
            behindKg = avg - goalPathKg(goal, today),
            pctDone = if (span == 0.0) 1.0 else ((goal.startKg - avg) / span).coerceIn(0.0, 1.0),
        )
    }

    /** One row per month that has readings, newest first. */
    fun monthly(points: List<DayPoint>, goal: Goal?, today: LocalDate): List<MonthRow> {
        val byMonth = points.filter { it.date <= today }.groupBy { YearMonth.from(it.date) }
        val months = byMonth.keys.sorted()
        val current = YearMonth.from(today)
        return months.mapIndexed { i, month ->
            val ps = byMonth.getValue(month)
            val soFar = month == current
            val end = if (soFar) today else month.atEndOfMonth()
            val endAvg = avg7(points, end)
            val prev: Double? = if (i == 0) {
                goal?.takeIf { YearMonth.from(it.startDate) == month }?.startKg
            } else {
                avg7(points, months[i - 1].atEndOfMonth())
            }
            val target = goal?.let { goalPathKg(it, end) }
            val firstDay = goal?.startDate?.takeIf { YearMonth.from(it) == month } ?: month.atDay(1)
            MonthRow(
                month = month,
                avgKg = ps.map { it.reading.weightKg }.average(),
                changeKg = if (endAvg != null && prev != null) endAvg - prev else null,
                targetKg = target,
                onTarget = if (endAvg != null && target != null) endAvg <= target else null,
                avgFatPct = ps.mapNotNull { it.reading.composition.bodyFatPct }.averageOrNull(),
                avgLeanKg = ps.mapNotNull { it.reading.composition.leanMassKg }.averageOrNull(),
                daysWeighed = ps.size,
                daysInMonth = ChronoUnit.DAYS.between(firstDay, month.atEndOfMonth()).toInt() + 1,
                soFar = soFar,
            )
        }.reversed()
    }

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
}
