package app.timbang.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.timbang.core.MonthRow
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MonthlyTable(rows: List<MonthRow>, goalStart: LocalDate?) {
    Section("Monthly") {
        if (rows.isEmpty()) {
            Text("Monthly rows appear after the first reading.", color = Muted, fontSize = 13.sp)
            return@Section
        }
        val headers = listOf("Month", "Avg", "Change", "Target", "Fat", "Lean", "Days")
        val weights = listOf(1.45f, 0.9f, 1.15f, 1.2f, 0.8f, 0.9f, 1f)
        @Composable
        fun cells(values: List<String>, bold: Boolean = false, colors: List<Color?> = emptyList()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                values.forEachIndexed { i, v ->
                    Text(
                        v, Modifier.weight(weights[i]).padding(start = if (i == 0) 0.dp else 4.dp), fontSize = 12.sp,
                        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                        color = colors.getOrNull(i) ?: if (bold) Muted else Color.Unspecified,
                        textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                        maxLines = if (bold) 1 else 2, softWrap = !bold,
                    )
                }
            }
        }
        cells(headers, bold = true)
        rows.forEach { r ->
            HorizontalDivider(color = Color(0x11000000))
            val name = r.month.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            val label = when {
                r.soFar -> "$name so far"
                goalStart != null && goalStart.dayOfMonth > 1 && YearMonth.from(goalStart) == r.month -> "$name from ${ordinal(goalStart.dayOfMonth)}"
                else -> name
            }
            val mark = when (r.onTarget) { true -> " ✓"; false -> " ⚠"; null -> "" }
            cells(
                listOf(
                    label, kg(r.avgKg), signed(r.changeKg), r.targetKg?.let { kg(it) + mark } ?: "–",
                    kg(r.avgFatPct), kg(r.avgLeanKg), "${r.daysWeighed}/${r.daysInMonth}",
                ),
                colors = listOf(null, null, null, when (r.onTarget) { true -> Good; false -> Orange; null -> null }),
            )
        }
        Text(
            "Change and ✓/⚠ use the 7-day average at month end. Target is the goal path at month end.",
            fontSize = 11.sp, color = Muted, modifier = Modifier.padding(top = 8.dp),
        )
    }
}


fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}
