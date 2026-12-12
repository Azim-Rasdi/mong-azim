package app.timbang.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.timbang.core.HcStatus
import app.timbang.core.Person
import kotlin.math.roundToInt

/** The teal card at the top: live weight while the owner stands on the scale, then the saved reading. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeighCard(
    session: Session,
    people: List<Person>,
    onChoose: (personId: String?) -> Unit,
    onChange: (readingId: String, personId: String?) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val last = session.last
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Teal).padding(20.dp),
    ) {
        val status = when {
            session.error != null -> "⚠ ${session.error}"
            !session.listening -> "Not listening"
            session.needsPerson -> "Done, step off"
            session.phase == Phase.MEASURING -> "Measuring… stay still"
            session.phase == Phase.DONE -> "Done, step off"
            else -> "Listening · step on the scale"
        }
        Text(status, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(kg(session.live ?: last?.weightKg), color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("kg", color = Color.White.copy(alpha = 0.8f), fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
        }

        if (session.needsPerson) {
            Text("Whose reading is ${kg(session.pendingKg)} kg?", color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.padding(top = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                people.forEach { p ->
                    Button(onClick = { onChoose(p.id) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Teal)) {
                        Text(p.name)
                    }
                }
                OutlinedButton(onClick = { onChoose(null) }) { Text("Someone else", color = Color.White) }
            }
            return@Column
        }

        if (last != null && session.phase == Phase.DONE) {
            val c = last.composition
            val parts = listOfNotNull(
                c.bodyFatPct?.let { "Fat ${kg(it)}%" },
                c.leanMassKg?.let { "Lean ${kg(it)} kg" },
                c.musclePct?.let { "Muscle ${kg(it)}%" },
                c.visceralFat?.let { "Visceral ${it.roundToInt()}" },
                c.bmrKcal?.let { "BMR ${"%,d".format(it.roundToInt())}" },
            )
            if (parts.isNotEmpty()) Text(parts.joinToString("   "), color = Color.White, fontSize = 13.sp)
            else Text("Weight only — step on barefoot for body composition", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
            Spacer(Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val name = people.firstOrNull { it.id == last.personId }?.name ?: "Someone else"
                Text("$name · ", color = Color.White, fontSize = 13.sp)
                TextButton(onClick = { picking = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("Not you? Change", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(hcLabel(last.hcStatus), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            }
        }
    }

    if (picking && last != null) {
        PersonPicker(
            title = "Whose reading is ${kg(last.weightKg)} kg?",
            people = people,
            onPick = { onChange(last.id, it); picking = false },
            onDismiss = { picking = false },
        )
    }
}

fun hcLabel(s: HcStatus) = when (s) {
    HcStatus.PENDING -> "Health Connect · sending"
    HcStatus.WRITTEN -> "Health Connect ✓"
    HcStatus.FAILED -> "Health Connect ⚠ will retry"
    HcStatus.NOT_SENT -> "Kept on phone"
    HcStatus.IMPORTED -> "From Health Connect"
}

@Composable
fun PersonPicker(title: String, people: List<Person>, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                people.forEach { p -> TextButton(onClick = { onPick(p.id) }) { Text(p.name) } }
                TextButton(onClick = { onPick(null) }) { Text("Someone else") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
