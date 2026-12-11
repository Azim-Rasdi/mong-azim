package app.timbang

import android.content.Context
import app.timbang.backup.BackupLocation
import app.timbang.backup.BackupService
import app.timbang.data.Repository
import app.timbang.data.SettingsStore
import app.timbang.data.TimbangDatabase
import app.timbang.data.timbangSettings
import app.timbang.hc.HealthConnectWriter

/** The app's few long-lived objects, created once. */
object Graph {
    @Volatile private var repository: Repository? = null

    fun repo(context: Context): Repository = repository ?: synchronized(this) {
        repository ?: Repository(
            TimbangDatabase.open(context.applicationContext),
            SettingsStore(context.applicationContext.timbangSettings),
        ).also { repository = it }
    }

    fun backups(context: Context): BackupService {
        val app = context.applicationContext
        return BackupService(repo(app), { tree -> BackupLocation.open(app, tree) })
    }

    fun healthConnect(context: Context) = HealthConnectWriter(context.applicationContext, repo(context))
}
