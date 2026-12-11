package app.timbang.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.timbang.core.AUTO_RANGE_KG
import app.timbang.core.Goal
import app.timbang.core.Person
import app.timbang.core.Sex
import java.time.LocalDate
import java.util.UUID

/** Add or edit someone who uses the scale. Dates are chosen from a calendar. */
@Composable
fun PersonEditor(initial: Person?, onSave: (Person) -> Unit, onDismiss: () -> Unit, defaultHealthConnect: Boolean = false) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var sex by remember { mutableStateOf(initial?.sex) }
    var birth by remember { mutableStateOf(initial?.birthDate) }
    var height by remember { mutableStateOf(initial?.heightCm?.let { kg(it, 0) } ?: "") }
    var minKg by remember { mutableStateOf(initial?.minKg?.let { kg(it) } ?: "") }
    var maxKg by remember { mutableStateOf(initial?.maxKg?.let { kg(it) } ?: "") }
    var hc by remember { mutableStateOf(initial?.sendsToHealthConnect ?: defaultHealthConnect) }
    var goalOn by remember { mutableStateOf(initial?.goal != null) }
    var gStart by remember { mutableStateOf(initial?.goal?.startDate ?: LocalDate.now()) }
    var gStartKg by remember { mutableStateOf(initial?.goal?.startKg?.let { kg(it) } ?: "") }
    var gKg by remember { mutableStateOf(initial?.goal?.goalKg?.let { kg(it) } ?: "") }
    var gDate by remember { mutableStateOf(initial?.goal?.goalDate) }

    fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    val goal = if (goalOn) {
        val a = gStart; val b = num(gStartKg); val c = num(gKg); val d = gDate
        if (a != null && b != null && c != null && d != null && d.isAfter(a)) Goal(a, b, c, d) else null
    } else null
    val lo = num(minKg); val hi = num(maxKg)
    val rangeBlank = minKg.isBlank() && maxKg.isBlank()
    val rangeOk = rangeBlank || (lo != null && hi != null && lo <= hi)
    val valid = name.isNotBlank() && rangeOk &&
        (height.isBlank() || num(height) != null) && (!goalOn || goal != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add person" else "Edit ${initial.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Field("Name", name) { name = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = sex == Sex.MALE, onClick = { sex = Sex.MALE }, label = { Text("Male") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = sex == Sex.FEMALE, onClick = { sex = Sex.FEMALE }, label = { Text("Female") })
                }
                DateField(
                    "Birth date", birth, { birth = it }, allowed = { !it.isAfter(LocalDate.now()) },
                    clearable = true, initialShown = LocalDate.now().minusYears(30),
                )
                Field("Height (cm)", height, KeyboardType.Decimal) { height = it }
                Small("Readings in this range are guessed to be this person's. Leave blank to set it to ${kg(AUTO_RANGE_KG, 0)} kg either side of their first weigh-in:")
                Row {
                    Field("From kg", minKg, KeyboardType.Decimal, Modifier.weight(1f)) { minKg = it }
                    Spacer(Modifier.width(8.dp))
                    Field("To kg", maxKg, KeyboardType.Decimal, Modifier.weight(1f)) { maxKg = it }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Send to Health Connect", Modifier.weight(1f))
                    Switch(checked = hc, onCheckedChange = { hc = it })
                }
                Small("Only one person (the phone's owner) can send to Health Connect.")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Weight goal", Modifier.weight(1f))
                    Switch(checked = goalOn, onCheckedChange = { goalOn = it })
                }
                if (goalOn) {
                    DateField("Start date", gStart, { if (it != null) gStart = it })
                    Field("Start kg", gStartKg, KeyboardType.Decimal) { gStartKg = it }
                    Field("Goal kg", gKg, KeyboardType.Decimal) { gKg = it }
                    DateField("Goal date", gDate, { gDate = it }, allowed = { s -> gStart.let { s.isAfter(it) } })
                }
                if (!valid) Small("Fill in a name; a weight range needs both numbers (from ≤ to) or neither; a goal needs both weights and a goal date after the start.")
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    Person(
                        id = initial?.id ?: UUID.randomUUID().toString(), name = name.trim(), sex = sex,
                        birthDate = birth, heightCm = num(height), minKg = if (rangeBlank) null else lo, maxKg = if (rangeBlank) null else hi,
                        sendsToHealthConnect = hc, goal = goal,
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type), modifier = modifier.padding(vertical = 2.dp),
    )
}
