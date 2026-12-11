package app.timbang.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.timbang.R
import app.timbang.core.UpdateCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Version, a download link when a newer release is out, and the coffee QR. */
@Composable
fun AppFooter() {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    AppFooter(
        version,
        checkUpdate = { latestRelease(version) },
        openUrl = { url ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        },
    )
}

@Composable
fun AppFooter(version: String, checkUpdate: suspend () -> UpdateCheck.Update?, openUrl: (String) -> Unit) {
    val update by produceState<UpdateCheck.Update?>(null, version) { value = runCatching { checkUpdate() }.getOrNull() }
    var showQr by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Timbang $version", fontSize = 12.sp, color = Muted)
        update?.let { u ->
            Text("Update available — you have $version", fontSize = 12.sp, color = Good)
            TextButton(onClick = { openUrl(u.url) }) { Text("Download ${u.version}") }
        }
        TextButton(onClick = { showQr = true }) { Text("Like the app? Buy me a coffee ☕") }
    }
    if (showQr) {
        AlertDialog(
            onDismissRequest = { showQr = false },
            confirmButton = { TextButton(onClick = { showQr = false }) { Text("Close") } },
            title = { Text("Buy me a coffee") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.coffee_qr), contentDescription = "DuitNow QR code", Modifier.fillMaxWidth())
                    Text(
                        "Screenshot this and scan it in your banking or e-wallet app (DuitNow QR). Thank you!",
                        fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
        )
    }
}

/** Asks GitHub once for the releases list; any failure just means "no update shown". */
private suspend fun latestRelease(current: String): UpdateCheck.Update? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(UpdateCheck.RELEASES_URL).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 8_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Timbang")
        try {
            if (c.responseCode != 200) null
            else UpdateCheck.newer(c.inputStream.bufferedReader().readText(), current)
        } finally { c.disconnect() }
    }.getOrNull()
}
