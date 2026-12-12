package app.timbang.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign

/**
 * When the goal is reached at the current pace. [date] is null when the weight is moving away from the goal,
 * or when the goal is more than [Progress.HORIZON_DAYS] away ([beyondHorizon]).
 */
data class Forecast(val date: LocalDate?, val kgPerWeek: Double, val beyondHorizon: Boolean)

/** The goal split into [total] equal steps; [nextKg] is the weight of the next one (null when all are done). */
data class Milestones(val done: Int, val total: Int, val nextKg: Double?)

/** Change between the first and last week of composition readings in the last month. */
data class BodyChange(val days: Int, val weightKg: Double, val fatKg: Double, val leanKg: Double, val leanHolding: Boolean)

object Progress {
    /** At least this many days of weigh-ins before a forecast is shown: early lines are too optimistic. */
    const val MIN_DAYS = 14
    /** Pace is the trend of the 7-day average over this many days. */
    const val PACE_DAYS = 21
    const val HORIZON_DAYS = 183
    const val MILESTONES = 10
    /** Lean mass counts as holding if it fell by less than this (the same rule as the AI prompt). */
    const val LEAN_HOLDING_KG = 0.5

    fun forecast(points: List<DayPoint>, goal: Goal, today: LocalDate): Forecast? {
        val first = points.firstOrNull()?.date ?: return null
        if (ChronoUnit.DAYS.between(first, today) < MIN_DAYS - 1) return null
        val avg = DashboardStats.avg7(points, today) ?: return null
        val losing = goal.goalKg < goal.startKg
        if (if (losing) avg <= goal.goalKg else avg >= goal.goalKg) return null

        val series = (0 until PACE_DAYS).mapNotNull { back ->
            val d = today.minusDays(back.toLong())
            DashboardStats.avg7(points, d)?.let { -back.toDouble() to it }
        }
        if (series.size < 7) return null
        val perDay = slope(series)
        val need = goal.goalKg - avg
        if (perDay == 0.0 || sign(perDay) != sign(need)) return Forecast(null, perDay * 7, false)
        val days = ceil(need / perDay).toLong()
        return if (days > HORIZON_DAYS) Forecast(null, perDay * 7, true) else Forecast(today.plusDays(days), perDay * 7, false)
    }

    fun milestones(goal: Goal, avgKg: Double): Milestones {
        val step = (goal.startKg - goal.goalKg) / MILESTONES
        if (step == 0.0) return Milestones(MILESTONES, MILESTONES, null)
        val done = floor((goal.startKg - avgKg) / step + 1e-9).toInt().coerceIn(0, MILESTONES)
        return Milestones(done, MILESTONES, if (done < MILESTONES) goal.startKg - step * (done + 1) else null)
    }

    fun bodyChange(points: List<DayPoint>, today: LocalDate): BodyChange? {
        val comp = points.filter {
            it.date in today.minusDays(29)..today &&
                it.reading.composition.bodyFatPct != null && it.reading.composition.leanMassKg != null
        }
        val first = comp.firstOrNull() ?: return null
        val last = comp.last()
        if (last.date < today.minusDays(6)) return null
        val days = ChronoUnit.DAYS.between(first.date, last.date).toInt()
        if (days < MIN_DAYS) return null
        val start = comp.filter { it.date <= first.date.plusDays(6) }
        val end = comp.filter { it.date >= last.date.minusDays(6) }
        fun List<DayPoint>.weight() = map { it.reading.weightKg }.average()
        fun List<DayPoint>.fat() = map { it.reading.weightKg * it.reading.composition.bodyFatPct!! / 100 }.average()
        fun List<DayPoint>.lean() = map { it.reading.composition.leanMassKg!! }.average()
        val lean = end.lean() - start.lean()
        return BodyChange(days, end.weight() - start.weight(), end.fat() - start.fat(), lean, lean > -LEAN_HOLDING_KG)
    }

    /** Least-squares slope of y over x. */
    private fun slope(xy: List<Pair<Double, Double>>): Double {
        val mx = xy.map { it.first }.average()
        val my = xy.map { it.second }.average()
        val den = xy.sumOf { (x, _) -> (x - mx) * (x - mx) }
        return if (den == 0.0) 0.0 else xy.sumOf { (x, y) -> (x - mx) * (y - my) } / den
    }
}
