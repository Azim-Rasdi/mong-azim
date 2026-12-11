package app.timbang.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile

/** The backup folder the owner picks once (Storage Access Framework; Google Drive appears there). */
object BackupLocation {
    /** Launch with `null`; the result is the chosen folder's tree URI, or null if cancelled. */
    val pick = ActivityResultContracts.OpenDocumentTree()

    /** Keeps access to the chosen folder across restarts. */
    fun remember(context: Context, tree: Uri) {
        context.contentResolver.takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    }

    /** The folder behind [treeUri], or null when its permission is gone. */
    fun open(context: Context, treeUri: String): BackupFolder? {
        val uri = Uri.parse(treeUri)
        val granted = context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        if (!granted) return null
        val dir = DocumentFile.fromTreeUri(context, uri)?.takeIf { it.isDirectory && it.canWrite() } ?: return null
        return SafBackupFolder(context, dir)
    }

    fun readText(context: Context, file: Uri): String =
        context.contentResolver.openInputStream(file)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("Can't read the chosen file")
}

private class SafBackupFolder(private val context: Context, private val dir: DocumentFile) : BackupFolder {
    override fun overwrite(name: String, bytes: ByteArray) {
        val file = dir.findFile(name) ?: dir.createFile("application/json", name) ?: error("Can't create $name")
        // "wt" truncates, so the one file is replaced rather than appended to.
        context.contentResolver.openOutputStream(file.uri, "wt")?.use { it.write(bytes) } ?: error("Can't write $name")
    }
}
