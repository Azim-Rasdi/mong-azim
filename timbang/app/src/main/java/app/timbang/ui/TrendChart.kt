package app.timbang.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.timbang.core.DashboardStats
import app.timbang.core.DayPoint
import app.timbang.core.Goal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor

/** Morning weights (dots), their 7-day average (line) and the goal path (dashed). */
@Composable
fun TrendChart(points: List<DayPoint>, goal: Goal?, today: LocalDate) {
    var range by rememberSaveable { mutableStateOf("1M") }
    Section("Weight vs goal path") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("1M", "3M", "All").forEach { r ->
                FilterChip(selected = range == r, onClick = { range = r }, label = { Text(r) })
            }
        }
        val first = points.firstOrNull()?.date
        if (first == null) {
            Text("No readings yet", color = Muted, modifier = Modifier.padding(vertical = 24.dp))
            return@Section
        }
        val earliest = minOf(first, goal?.startDate ?: first)
        val from = when (range) {
            "1M" -> maxOf(earliest, today.minusMonths(1))
            "3M" -> maxOf(earliest, today.minusMonths(3))
            else -> earliest
        }
        val shown = points.filter { it.date >= from && it.date <= today }
        val avg = shown.mapNotNull { p -> DashboardStats.avg7(points, p.date)?.let { p.date to it } }
        val path = goal?.let { g -> listOf(from, today).map { it to DashboardStats.goalPathKg(g, it) } }.orEmpty()
        if (shown.isEmpty() && path.isEmpty()) {
            Text("No readings in this range", color = Muted, modifier = Modifier.padding(vertical = 24.dp))
            return@Section
        }
        SeriesChart(from, today, shown.map { it.date to it.reading.weightKg }, avg, path)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("● Morning", fontSize = 11.sp, color = Teal.copy(alpha = 0.6f))
            Text("━ 7-day avg", fontSize = 11.sp, color = Teal)
            if (goal != null) Text("┅ Goal path", fontSize = 11.sp, color = Orange)
        }
    }
}

/** Dots for daily values, a solid line for their average and an optional dashed straight line, from [from] to [today]. */
@Composable
fun SeriesChart(
    from: LocalDate,
    today: LocalDate,
    dots: List<Pair<LocalDate, Double>>,
    line: List<Pair<LocalDate, Double>>,
    dashed: List<Pair<LocalDate, Double>> = emptyList(),
    labelDigits: Int = 0,
) {
    val values = dots.map { it.second } + line.map { it.second } + dashed.map { it.second }
    if (values.isEmpty()) return
    val pad = if (labelDigits == 0) 0.5 else 0.2
    val lo = if (labelDigits == 0) floor(values.min() - pad) else values.min() - pad
    val hi = if (labelDigits == 0) ceil(values.max() + pad) else values.max() + pad
    val days = ChronoUnit.DAYS.between(from, today).coerceAtLeast(1).toFloat()

    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.height(180.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf(hi, (hi + lo) / 2, lo).forEach { Text(kg(it, labelDigits), fontSize = 10.sp, color = Muted) }
        }
        Box(Modifier.weight(1f).height(180.dp).padding(start = 6.dp)) {
            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                fun x(d: LocalDate) = size.width * ChronoUnit.DAYS.between(from, d) / days
                fun y(v: Double) = (size.height * (hi - v) / (hi - lo)).toFloat()
                listOf(hi, (hi + lo) / 2, lo).forEach {
                    drawLine(Color(0x14000000), Offset(0f, y(it)), Offset(size.width, y(it)), 1f)
                }
                if (dashed.size == 2) {
                    drawLine(
                        Orange, Offset(x(dashed[0].first), y(dashed[0].second)), Offset(x(dashed[1].first), y(dashed[1].second)),
                        strokeWidth = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                    )
                }
                dots.forEach { (d, v) -> drawCircle(Teal.copy(alpha = 0.35f), 5f, Offset(x(d), y(v))) }
                if (line.size > 1) {
                    val p = Path().apply {
                        line.forEachIndexed { i, (d, v) -> if (i == 0) moveTo(x(d), y(v)) else lineTo(x(d), y(v)) }
                    }
                    drawPath(p, Teal, style = Stroke(width = 5f))
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(shortDate(from), fontSize = 10.sp, color = Muted)
        Text(shortDate(from.plusDays((days / 2).toLong())), fontSize = 10.sp, color = Muted)
        Text(shortDate(today), fontSize = 10.sp, color = Muted)
    }
}
