package app.timbang.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.timbang.backup.BackupLocation
import app.timbang.core.Backup
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface ChooserState {
    data object Idle : ChooserState
    data object Working : ChooserState
    data class Done(val check: FolderCheck) : ChooserState
}

/**
 * Picks the backup folder. A folder that already holds a backup is never overwritten without asking:
 * the owner restores it or starts new. [onSaved] runs once a backup has been written and read back.
 */
@Composable
fun BackupFolderChooser(vm: MainViewModel, chooseLabel: String, onSaved: () -> Unit = {}) {
    val context = LocalContext.current
    var state by remember { mutableStateOf<ChooserState>(ChooserState.Idle) }
    fun report(check: FolderCheck) { state = ChooserState.Done(check) }
    val launcher = rememberLauncherForActivityResult(BackupLocation.pick) { uri: Uri? ->
        if (uri != null) {
            BackupLocation.remember(context, uri)
            state = ChooserState.Working
            vm.chooseBackupFolder(uri.toString(), ::report)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (val s = state) {
            ChooserState.Idle -> Button(onClick = { launcher.launch(null) }) { Text(chooseLabel) }
            ChooserState.Working -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text("Working on the backup…")
            }
            is ChooserState.Done -> when (val c = s.check) {
                FolderCheck.Saved -> {
                    Text("✅ Backup saved and checked. It updates every day.")
                    Button(onClick = { state = ChooserState.Idle; onSaved() }) { Text("Done") }
                }
                is FolderCheck.Found -> {
                    Text("This folder already has a Timbang backup: ${describe(c.backup)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { state = ChooserState.Working; vm.useFoundBackup(c.backup, restore = true, ::report) }) {
                            Text("Restore it")
                        }
                        OutlinedButton(onClick = { state = ChooserState.Working; vm.useFoundBackup(c.backup, restore = false, ::report) }) {
                            Text("Start new")
                        }
                    }
                    Small("Restore brings those people and readings onto this phone. Start new replaces that file with this phone's data.")
                }
                is FolderCheck.Failed -> {
                    Text("⚠ ${c.message}")
                    Button(onClick = { launcher.launch(null) }, modifier = Modifier.padding(top = 4.dp)) { Text("Choose again") }
                }
            }
        }
    }
}

private val backupTimeFmt = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

/** "from 11 Dec 2026, 10:14 · Owner, Child · 120 readings". */
internal fun describe(b: Backup): String {
    val time = runCatching { OffsetDateTime.parse(b.backupTime).format(backupTimeFmt) }.getOrNull()
    val names = b.people.joinToString(", ") { it.name }.ifEmpty { "no people" }
    val count = if (b.readings.size == 1) "1 reading" else "${b.readings.size} readings"
    return listOfNotNull(time?.let { "from $it" }, names, count).joinToString(" · ")
}
