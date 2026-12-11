package app.timbang.backup

import app.timbang.core.BackupCodec
import app.timbang.data.Repository
import kotlinx.coroutines.flow.first

/** Somewhere a backup file can be written, replacing any file of the same name. */
interface BackupFolder {
    fun overwrite(name: String, bytes: ByteArray)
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

    /** Overwrites the single backup file and records the outcome for Settings. */
    suspend fun backup(): Result<Unit> {
        val result = runCatching {
            val tree = repo.settings.backupTreeUri.first() ?: error("No backup folder chosen")
            val folder = openFolder(tree) ?: error("Can't open the backup folder; choose it again in Settings")
            folder.overwrite(FILE_NAME, BackupCodec.encode(repo.snapshot()).toByteArray(Charsets.UTF_8))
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
