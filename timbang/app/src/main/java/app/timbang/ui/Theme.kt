package app.timbang.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val Teal = Color(0xFF0F5C5C)
val Orange = Color(0xFFC46A12)
val Good = Color(0xFF2E7D4F)
val Muted = Color(0xFF6B7280)
val Paper = Color(0xFFF6F5F1)

@Composable
fun TimbangTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Teal, onPrimary = Color.White, secondary = Orange, background = Paper, surface = Color.White,
        ),
        content = content,
    )
}

/** White rounded card with an optional small caps title, as in the mockup. */
@Composable
fun Section(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Muted, letterSpacing = 0.8.sp)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 6.dp))
            }
            content()
        }
    }
}

fun kg(v: Double?, digits: Int = 1): String = v?.let { String.format(Locale.ROOT, "%.${digits}f", it) } ?: "–"

fun signed(v: Double?, digits: Int = 1): String = v?.let {
    val s = String.format(Locale.ROOT, "%.${digits}f", kotlin.math.abs(it))
    when {
        s.toDouble() == 0.0 -> "±$s"
        it < 0 -> "−$s"
        else -> "+$s"
    }
} ?: "–"

private val dayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val timeFmt = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)

fun date(d: java.time.LocalDate?): String = d?.format(dayFmt) ?: "–"
fun shortDate(d: java.time.LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
fun dateTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFmt)
