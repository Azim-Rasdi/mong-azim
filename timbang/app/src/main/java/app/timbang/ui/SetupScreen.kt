package app.timbang.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import app.timbang.Graph
import app.timbang.backup.BackupLocation
import app.timbang.ble.ScaleScanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private enum class Step { PERMISSIONS, SCALE, ME, HEALTH, BACKUP }

/**
 * First run: permissions → step on the scale (its address is registered) → add yourself →
 * Health Connect → backup folder. After "Forget and register again" only the scale step shows.
 */
@Composable
fun SetupScreen(state: UiState, vm: MainViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val firstRun = rememberSaveable { state.people.isEmpty() }
    fun next(after: Step?): Step? = when {
        !hasBlePermissions(context) -> Step.PERMISSIONS
        state.scaleAddress == null && (after == null || after < Step.SCALE) -> Step.SCALE
        state.people.isEmpty() && (after == null || after < Step.ME) -> Step.ME
        firstRun && (after == null || after < Step.HEALTH) -> Step.HEALTH
        firstRun && (after == null || after < Step.BACKUP) -> Step.BACKUP
        else -> null
    }
    var step by rememberSaveable { mutableStateOf(next(null)) }
    fun advance() { step = next(step).also { if (it == null) onDone() } }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Timbang", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Teal)
        when (step) {
            Step.PERMISSIONS -> PermissionsStep { if (hasBlePermissions(context)) advance() }
            Step.SCALE -> ScaleStep(onFound = { vm.setScaleAddress(it); step = Step.SCALE.let { s -> next(s) }.also { n -> if (n == null) onDone() } })
            Step.ME -> MeStep(vm) { advance() }
            Step.HEALTH -> HealthStep(onNext = { vm.syncNow(); advance() })
            Step.BACKUP -> BackupStep(vm) { advance() }
            null -> LaunchedEffect(Unit) { onDone() }
        }
    }
}

@Composable
private fun PermissionsStep(onResult: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onResult() }
    Text("Timbang listens to your Mi scale over Bluetooth while the app is open. It never uses your location.")
    Button(onClick = { launcher.launch(blePermissions()) }) { Text("Allow Bluetooth") }
}

@Composable
private fun ScaleStep(onFound: (String) -> Unit) {
    val context = LocalContext.current
    val seen = remember { mutableStateListOf<String>() }
    var attempt by remember { mutableIntStateOf(0) }
    var timedOut by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(attempt) {
        seen.clear(); timedOut = false; error = null
        val scanner = ScaleScanner(context)
        val result = runCatching {
            // Wait for the first scale, then a few seconds more in case another one is nearby.
            withTimeoutOrNull(60_000) {
                scanner.discover().collect { a ->
                    if (a !in seen) seen.add(a)
                }
            }
        }
        error = result.exceptionOrNull()?.message
        timedOut = seen.isEmpty() && error == null
    }
    LaunchedEffect(seen.size) {
        if (seen.size == 1) {
            delay(3_000)
            if (seen.size == 1) onFound(seen.single())
        }
    }

    Text("Step on the scale", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    Text("Barefoot, until the number stops flashing. Timbang registers this scale and listens only to it from now on.")
    when {
        error != null -> Text("⚠ $error — turn Bluetooth on and try again.")
        timedOut -> Text("Didn't hear a scale. Step on it again.")
        seen.isEmpty() -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.padding(4.dp)); Text("Listening…")
        }
        seen.size == 1 -> Text("Found a scale — registering…")
        else -> {
            Text("More than one scale is nearby. Which one is yours?")
            seen.forEach { a -> OutlinedButton(onClick = { onFound(a) }) { Text(a) } }
        }
    }
    if (error != null || timedOut) Button(onClick = { attempt++ }) { Text("Try again") }
}

@Composable
private fun MeStep(vm: MainViewModel, onSaved: () -> Unit) {
    var open by remember { mutableStateOf(true) }
    Text("Add yourself", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    Text("Height, birth date and sex are needed for body composition. Your readings go to Health Connect; family members you add later stay on the phone.")
    Button(onClick = { open = true }) { Text("Add me") }
    if (open) {
        PersonEditor(
            initial = null, defaultHealthConnect = true,
            onSave = { vm.savePerson(it); open = false; onSaved() }, onDismiss = { open = false },
        )
    }
}

@Composable
private fun HealthStep(onNext: () -> Unit) {
    val context = LocalContext.current
    val hc = remember { Graph.healthConnect(context) }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { onNext() }
    Text("Health Connect", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    Text("Write your weight and body composition to Health Connect, where Google Fit and other apps can read it.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { launcher.launch(hc.permissions) }, enabled = hc.isAvailable()) { Text("Allow") }
        OutlinedButton(onClick = onNext) { Text("Skip") }
    }
    if (!hc.isAvailable()) Small("Health Connect isn't installed; you can allow it later in Settings.")
}

@Composable
private fun BackupStep(vm: MainViewModel, onNext: () -> Unit) {
    val context = LocalContext.current
    // "checking", "ok" or an error message; null before a folder is chosen.
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(BackupLocation.pick) { uri: Uri? ->
        if (uri != null) {
            BackupLocation.remember(context, uri)
            status = "checking"
            vm.chooseBackupFolder(uri.toString()) { r ->
                status = r.exceptionOrNull()?.let { it.message ?: "Backup failed" } ?: "ok"
            }
        }
    }
    Text("Daily backup to Google Drive", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    when (status) {
        null -> {
            Text("Tap below, open Google Drive (☰ › Drive), go to My Drive and tap \"Use this folder\". " +
                "Timbang makes a ${app.timbang.backup.SUBFOLDER} folder there with one file, timbang-backup.json, replaced each day.")
            Button(onClick = { launcher.launch(null) }) { Text("Choose Google Drive") }
        }
        "checking" -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.padding(2.dp))
            Text("Writing the first backup and reading it back…")
        }
        "ok" -> {
            Text("✅ Backup saved and checked: ${app.timbang.backup.SUBFOLDER}/timbang-backup.json. It updates every day.")
            Button(onClick = onNext) { Text("Done") }
        }
        else -> {
            Text("⚠ $status")
            Button(onClick = { launcher.launch(null) }) { Text("Choose again") }
        }
    }
}
