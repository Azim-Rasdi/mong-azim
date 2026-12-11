package app.timbang.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.timbangSettings: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Small app settings: the registered scale, the backup folder and the last backup result. */
class SettingsStore(private val store: DataStore<Preferences>) {
    private object Keys {
        val scaleAddress = stringPreferencesKey("scale_address")
        val backupTreeUri = stringPreferencesKey("backup_tree_uri")
        val lastBackupMillis = longPreferencesKey("last_backup_millis")
        val lastBackupError = stringPreferencesKey("last_backup_error")
    }

    val scaleAddress: Flow<String?> = store.data.map { it[Keys.scaleAddress] }
    val backupTreeUri: Flow<String?> = store.data.map { it[Keys.backupTreeUri] }
    val lastBackupMillis: Flow<Long?> = store.data.map { it[Keys.lastBackupMillis] }
    val lastBackupError: Flow<String?> = store.data.map { it[Keys.lastBackupError] }

    suspend fun setScaleAddress(v: String?) = put(Keys.scaleAddress, v)
    suspend fun setBackupTreeUri(v: String?) = put(Keys.backupTreeUri, v)

    /** Records a backup attempt: success clears the error, failure keeps the last good time. */
    suspend fun recordBackup(atMillis: Long, error: String?) {
        store.edit {
            if (error == null) {
                it[Keys.lastBackupMillis] = atMillis
                it.remove(Keys.lastBackupError)
            } else {
                it[Keys.lastBackupError] = error
            }
        }
    }

    private suspend fun <T> put(key: Preferences.Key<T>, v: T?) {
        store.edit { if (v == null) it.remove(key) else it[key] = v }
    }
}
