package app.timbang.backup

import app.timbang.core.Backup
import app.timbang.core.BackupCodec
import app.timbang.data.Repository
import kotlinx.coroutines.flow.first

/** Somewhere a backup file can be written, replacing any file of the same name, and read back. */
interface BackupFolder {
    fun overwrite(name: String, bytes: ByteArray)
    fun read(name: String): ByteArray?
}

/** Writes and reads timbang-backup.json; [openFolder] turns the saved folder URI into a writable folder. */
class BackupService(
    private val repo: Repository,
    private val openFolder: (treeUri: String) -> BackupFolder?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val FILE_NAME = "timbang-backup.json"
    }

    /** The backup already in the chosen folder, or null when there is none (or it isn't a Timbang backup). Changes nothing. */
    suspend fun peek(): Backup? = runCatching {
        val tree = repo.settings.backupTreeUri.first() ?: return null
        val bytes = openFolder(tree)?.read(FILE_NAME) ?: return null
        BackupCodec.decode(bytes.toString(Charsets.UTF_8)).getOrNull()
    }.getOrNull()

    /** Overwrites the single backup file and records the outcome for Settings. */
    suspend fun backup(): Result<Unit> {
        val result = runCatching {
            val tree = repo.settings.backupTreeUri.first() ?: error("No backup folder chosen")
            val folder = openFolder(tree) ?: error("Can't open the backup folder; choose it again in Settings")
            val snapshot = repo.snapshot()
            folder.overwrite(FILE_NAME, BackupCodec.encode(snapshot).toByteArray(Charsets.UTF_8))
            // Read it back: a backup only counts once the file there decodes to what was written.
            val back = folder.read(FILE_NAME)?.let { BackupCodec.decode(it.toString(Charsets.UTF_8)).getOrNull() }
            check(back == snapshot) { "The backup file didn't read back the same; check the folder and try again" }
        }
        repo.settings.recordBackup(clock(), result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName })
        return result
    }

    /** Restores from a backup's text; returns how many readings were added. Nothing changes on failure. */
    suspend fun restore(text: String): Result<Int> {
        val backup = BackupCodec.decode(text).getOrElse { return Result.failure(it) }
        val before = repo.readings().first().size
        repo.restore(backup)
        return Result.success(repo.readings().first().size - before)
    }
}
