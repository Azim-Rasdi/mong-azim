package app.timbang.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.timbang.core.Reading
import app.timbang.core.ReadingsCsv
import java.io.File

@Composable
fun HistoryScreen(state: UiState, vm: MainViewModel) {
    val context = LocalContext.current
    var changing by remember { mutableStateOf<Reading?>(null) }
    var deleting by remember { mutableStateOf<Reading?>(null) }
    val names = state.people.associate { it.id to it.name }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("History", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.weight(1f))
            Button(onClick = { shareCsv(context, state.readings, names) }, enabled = state.readings.isNotEmpty()) {
                Text("Export CSV")
            }
        }
        LazyColumn(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.readings.sortedByDescending { it.timeMillis }, key = { it.id }) { r ->
                Section {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${kg(r.weightKg)} kg", fontWeight = FontWeight.SemiBold)
                            Small("${dateTime(r.timeMillis)} · ${names[r.personId] ?: "Someone else"}")
                            Small(
                                listOfNotNull(
                                    r.composition.bodyFatPct?.let { "Fat ${kg(it)}%" },
                                    r.composition.leanMassKg?.let { "Lean ${kg(it)} kg" },
                                    r.composition.musclePct?.let { "Muscle ${kg(it)}%" },
                                    hcLabel(r.hcStatus),
                                ).joinToString(" · "),
                            )
                        }
                        TextButton(onClick = { changing = r }) { Text("Change") }
                        TextButton(onClick = { deleting = r }) { Text("Delete") }
                    }
                }
            }
        }
    }

    changing?.let { r ->
        PersonPicker("Whose reading is ${kg(r.weightKg)} kg?", state.people,
            onPick = { vm.changePerson(r.id, it); changing = null }, onDismiss = { changing = null })
    }
    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${kg(r.weightKg)} kg from ${dateTime(r.timeMillis)}?") },
            text = { Text("It is also removed from Health Connect.") },
            confirmButton = { TextButton(onClick = { vm.deleteReading(r.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun shareCsv(context: Context, readings: List<Reading>, names: Map<String, String>) {
    val dir = File(context.cacheDir, "export").apply { mkdirs() }
    val file = File(dir, "timbang-readings.csv").apply { writeText(ReadingsCsv.build(readings, names)) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Export readings"))
}
