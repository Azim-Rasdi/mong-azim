package app.timbang.ui

import app.timbang.core.BodyChange
import app.timbang.core.Forecast
import app.timbang.core.Milestones
import app.timbang.core.Progress

/** "85" for whole kilograms, "85.5" otherwise. */
private fun goalKg(v: Double) = if (v % 1.0 == 0.0) kg(v, 0) else kg(v)

fun forecastText(f: Forecast?, goal: Double): String = when {
    f == null -> "Goal date estimate after ${Progress.MIN_DAYS / 7} weeks of weigh-ins"
    f.date != null -> "At this pace: ${goalKg(goal)} kg around ${date(f.date)}"
    f.beyondHorizon -> "At this pace: more than ${Progress.HORIZON_DAYS / 30} months to ${goalKg(goal)} kg"
    else -> "Not heading to ${goalKg(goal)} kg yet (${signed(f.kgPerWeek)} kg/week)"
}

fun milestoneText(m: Milestones): String =
    if (m.nextKg == null) "All ${m.total} milestones done 🎉" else "Milestone ${m.done} of ${m.total} · next ${kg(m.nextKg)} kg"

fun bodyChangeText(c: BodyChange): String =
    "Last ${c.days} days: ${signed(c.weightKg)} kg = fat ${signed(c.fatKg)} kg, lean ${signed(c.leanKg)} kg · " +
        if (c.leanHolding) "✓ lean holding" else "⚠ lean dropping"
