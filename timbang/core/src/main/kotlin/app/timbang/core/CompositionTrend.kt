package app.timbang.core

import java.time.LocalDate

/** Body composition measures shown as averages. [higherIsBetter] is null where neither way is "good". */
enum class Metric(val label: String, val unit: String, val higherIsBetter: Boolean?, val value: (Composition) -> Double?) {
    BODY_FAT("Body fat", "%", false, { it.bodyFatPct }),
    LEAN("Lean mass", "kg", true, { it.leanMassKg }),
    MUSCLE("Muscle", "%", true, { it.musclePct }),
    VISCERAL("Visceral fat", "", false, { it.visceralFat }),
    WATER("Body water", "%", null, { it.bodyWaterPct }),
}

/** A measure's 7-day average today, and how that average moved since 7 and 30 days ago. */
data class MetricRow(val metric: Metric, val avg7: Double, val weekChange: Double?, val monthChange: Double?)

/** Daily values of one measure and their 7-day average, for a chart. */
data class MetricSeries(val values: List<Pair<LocalDate, Double>>, val avg7: List<Pair<LocalDate, Double>>)

/**
 * Body composition from a bathroom scale jumps around from day to day (water, food, foot position), so the
 * dashboard shows 7-day averages, as it does for weight. Weigh-ins without composition (shoes on) are skipped.
 */
object CompositionTrend {
    fun avg7(points: List<DayPoint>, on: LocalDate, metric: Metric): Double? {
        val vs = points.filter { it.date in on.minusDays(6)..on }.mapNotNull { metric.value(it.reading.composition) }
        return if (vs.isEmpty()) null else vs.average()
    }

    fun rows(points: List<DayPoint>, today: LocalDate): List<MetricRow> = Metric.entries.mapNotNull { m ->
        val now = avg7(points, today, m) ?: return@mapNotNull null
        MetricRow(
            m, now,
            avg7(points, today.minusDays(7), m)?.let { now - it },
            avg7(points, today.minusDays(30), m)?.let { now - it },
        )
    }

    fun series(points: List<DayPoint>, from: LocalDate, today: LocalDate, metric: Metric): MetricSeries {
        val values = points.filter { it.date in from..today }
            .mapNotNull { p -> metric.value(p.reading.composition)?.let { p.date to it } }
        return MetricSeries(values, values.mapNotNull { (d, _) -> avg7(points, d, metric)?.let { d to it } })
    }
}
