package app.timbang.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.timbang.core.BodyChange
import app.timbang.core.CompositionTrend
import app.timbang.core.DayPoint
import app.timbang.core.Metric
import java.time.LocalDate
import kotlin.math.abs

/** Body composition as 7-day averages, how they moved over a week and a month, and a chart of one measure. */
@Composable
fun BodyCard(points: List<DayPoint>, today: LocalDate, bodyChange: BodyChange?) {
    if (points.none { it.reading.composition.bodyFatPct != null }) return
    val rows = CompositionTrend.rows(points, today)
    Section("Body composition") {
        if (rows.isEmpty()) {
            Small("No barefoot weigh-in in the last 7 days. Step on the scale barefoot to measure body fat.")
            return@Section
        }
        val weights = listOf(1.4f, 1.1f, 0.9f, 0.9f)
        @Composable
        fun cells(values: List<String>, bold: Boolean = false, colors: List<Color> = emptyList()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                values.forEachIndexed { i, v ->
                    Text(
                        v, Modifier.weight(weights[i]), fontSize = 13.sp, maxLines = 1,
                        fontWeight = if (bold) FontWeight.SemiBold else if (i == 1) FontWeight.Medium else FontWeight.Normal,
                        color = colors.getOrNull(i) ?: if (bold) Muted else Color.Unspecified,
                        textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                    )
                }
            }
        }
        cells(listOf("", "7-day avg", "1 week", "1 month"), bold = true)
        rows.forEach { r ->
            HorizontalDivider(color = Color(0x11000000))
            val digits = if (r.metric == Metric.VISCERAL) 0 else 1
            cells(
                listOf(r.metric.label, kg(r.avg7, digits) + r.metric.unit, signed(r.weekChange), signed(r.monthChange)),
                colors = listOf(Color.Unspecified, Color.Unspecified, changeColor(r.metric, r.weekChange), changeColor(r.metric, r.monthChange)),
            )
        }
        bodyChange?.let { Text(bodyChangeText(it), Modifier.padding(top = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium) }

        val charted = rows.map { it.metric }.filter { it != Metric.WATER }
        var metricName by rememberSaveable { mutableStateOf(Metric.BODY_FAT.name) }
        var range by rememberSaveable { mutableStateOf("1M") }
        val metric = charted.firstOrNull { it.name == metricName } ?: charted.first()
        LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(charted) { m -> FilterChip(selected = m == metric, onClick = { metricName = m.name }, label = { Text(m.label) }) }
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("1M", "3M").forEach { r -> FilterChip(selected = range == r, onClick = { range = r }, label = { Text(r) }) }
        }
        val from = today.minusMonths(if (range == "1M") 1 else 3)
        val s = CompositionTrend.series(points, from, today, metric)
        SeriesChart(from, today, s.values, s.avg7, labelDigits = if (metric == Metric.VISCERAL) 0 else 1)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("● Daily", fontSize = 11.sp, color = Teal.copy(alpha = 0.6f))
            Text("━ 7-day avg", fontSize = 11.sp, color = Teal)
        }
        Small("Bathroom-scale body composition jumps day to day; watch the 7-day average. Lean mass should hold steady while weight drops.")
    }
}

/** Green for a move in the good direction, orange for the other way, grey when tiny or neither. */
private fun changeColor(m: Metric, change: Double?): Color {
    val better = m.higherIsBetter ?: return Muted
    if (change == null || abs(change) < 0.05) return Muted
    return if ((change > 0) == better) Good else Orange
}
