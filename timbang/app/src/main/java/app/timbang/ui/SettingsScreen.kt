package app.timbang.ui

import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.LocalTime
import app.timbang.reminder.ReminderWorker
import app.timbang.core.Reminder
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TimePicker
import androidx.compose.material3.Switch
import androidx.compose.material3.ExperimentalMaterial3Api
import android.os.Build
import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.Modifier
import app.timbang.core.AiPrompts
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import app.timbang.Graph
import app.timbang.backup.BackupLocation
import app.timbang.backup.BackupWorker
import app.timbang.core.Person
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(state: UiState, vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Person?>(null) }
    var adding by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var hcRefresh by remember { mutableIntStateOf(0) }

    val hc = remember { Graph.healthConnect(context) }
    val hcGranted by produceState<Boolean?>(null, hcRefresh) { value = runCatching { hc.hasPermissions() }.getOrDefault(false) }
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        hcRefresh++
        vm.syncNow()
    }
    var importing by remember { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        importing = true
        scope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { hc.importFromOtherApps() } }
            importing = false
            message = n.fold(
                { when (it) { null -> "Import needs permission to read weight from Health Connect."; 0 -> "Nothing new in Health Connect."; else -> "Imported $it readings from Health Connect." } },
                { "Import failed: ${it.message}" },
            )
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { BackupLocation.readText(context, uri) }.mapCatching { Graph.backups(context).restore(it).getOrThrow() }
            }
            message = result.fold({ "Restored: $it new readings added." }, { "Restore failed: ${it.message}" })
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Teal)

        Section("Scale") {
            Text(state.scaleAddress?.let { "Registered: $it" } ?: "No scale registered")
            OutlinedButton(onClick = { forgetting = true }, modifier = Modifier.padding(top = 8.dp)) {
                Text("Forget and register again")
            }
        }

        Section("People") {
            state.people.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold)
                        Small(
                            (if (p.sendsToHealthConnect) " · Health Connect" else " · kept on phone") +
                                (p.goal?.let { " · goal ${kg(it.goalKg, 0)} kg by ${date(it.goalDate)}" } ?: ""),
                        )
                    }
                    TextButton(onClick = { editing = p }) { Text("Edit") }
                }
            }
            Button(onClick = { adding = true }, modifier = Modifier.padding(top = 8.dp)) { Text("Add person") }
        }

        Section("Daily backup") {
            Text(state.backupFolder?.let { "Folder: ${Uri.parse(it).lastPathSegment ?: it}" } ?: "No folder chosen")
            Small(
                when {
                    state.lastBackupError != null -> "⚠ ${state.lastBackupError}"
                    state.lastBackupMillis != null -> "Last backup: ${dateTime(state.lastBackupMillis)} ✅"
                    else -> "Not backed up yet"
                },
            )
            Small("One file, timbang-backup.json, replaced every day and after each reading.")
            Button(onClick = { BackupWorker.backupNow(context) }, enabled = state.backupFolder != null, modifier = Modifier.padding(top = 8.dp)) {
                Text("Back up now")
            }
            BackupFolderChooser(vm, chooseLabel = if (state.backupFolder == null) "Choose folder" else "Change folder")
            OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }) {
                Text("Restore from backup…")
            }
        }

        ReminderSection()

        AiSection()

        Section("Health Connect") {
            when {
                !hc.isAvailable() -> {
                    Text("Health Connect isn't available on this phone.")
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")))
                    }) { Text("Get Health Connect") }
                }
                hcGranted == true -> Text("Allowed ✓ — the owner's readings are written there.")
                else -> {
                    Text("Allow Timbang to write weight and body composition.")
                    Button(onClick = { hcLauncher.launch(hc.permissions) }, modifier = Modifier.padding(top = 8.dp)) { Text("Allow") }
                }
            }
            Small("Turn off openScale's Health Connect sync so readings aren't written twice.")
            if (hc.isAvailable()) {
                OutlinedButton(onClick = { importLauncher.launch(hc.readPermissions) }, enabled = !importing, modifier = Modifier.padding(top = 8.dp)) {
                    Text(if (importing) "Importing…" else "Import from Health Connect")
                }
                Small("Brings in weigh-ins other apps saved there, as yours. Ones already in Timbang are skipped.")
            }
        }

        message?.let { Small(it) }
        AppFooter()
    }

    if (adding || editing != null) {
        PersonEditor(
            initial = editing,
            onSave = { vm.savePerson(it); adding = false; editing = null },
            onDismiss = { adding = false; editing = null },
        )
    }
    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            title = { Text("Forget this scale?") },
            text = { Text("You'll step on the scale again to register it. Readings are kept.") },
            confirmButton = { TextButton(onClick = { vm.setScaleAddress(null); forgetting = false }) { Text("Forget") } },
            dismissButton = { TextButton(onClick = { forgetting = false }) { Text("Cancel") } },
        )
    }
}

/** The optional daily notification when the owner hasn't weighed in by the chosen time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { Graph.repo(context).settings }
    val on by settings.reminderOn.collectAsState(initial = false)
    val at by settings.reminderTime.collectAsState(initial = Reminder.DEFAULT_TIME)
    var picking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    fun save(enabled: Boolean, time: LocalTime) = scope.launch {
        settings.setReminder(enabled, time)
        ReminderWorker.schedule(context.applicationContext)
    }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        note = if (granted) null else "Notifications are off for Timbang: allow them in the phone's settings to get the reminder."
        save(true, at)
    }
    val timeText = at.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    Section("Weigh-in reminder") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Remind me at $timeText if I haven't weighed in", Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = { checked ->
                if (checked && Build.VERSION.SDK_INT >= 33) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else save(checked, at)
            })
        }
        TextButton(onClick = { picking = true }) { Text("Change time") }
        Small("Weighing every morning, before eating, gives the steadiest 7-day average.")
        note?.let { Small(it) }
    }
    if (picking) {
        val picker = rememberTimePickerState(at.hour, at.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { save(on, LocalTime.of(picker.hour, picker.minute)); picking = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            text = { TimePicker(picker) },
        )
    }
}

/** Copies the AI prompts (AI_PROMPTS.md) for pasting into Claude, ChatGPT, Gemini or any AI. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiSection() {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf<String?>(null) }
    Section("AI check-in") {
        Small("Paste into Claude, ChatGPT, Gemini or any AI. Setup (once): tests the Google Drive connection, schedules a daily check-in and builds a dashboard where the AI can, then analyses your progress. Daily: the analysis on its own. Without Drive access, attach timbang-backup.json.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { clipboard.setText(AnnotatedString(AiPrompts.SETUP)); copied = "Setup prompt copied" }) {
                Text("Copy setup prompt")
            }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(AiPrompts.DAILY_CHECK_IN)); copied = "Daily check-in prompt copied" }) {
                Text("Copy daily prompt")
            }
        }
        copied?.let { Small("✅ $it. Paste it into your AI chat.") }
    }
}
