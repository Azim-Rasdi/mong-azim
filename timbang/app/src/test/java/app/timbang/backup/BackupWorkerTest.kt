package app.timbang.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.timbang.core.BackupCodec
import app.timbang.core.Person
import app.timbang.core.Sex
import app.timbang.core.WeighIn
import app.timbang.data.Repository
import app.timbang.data.SettingsStore
import app.timbang.data.TimbangDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** A plain directory standing in for the chosen Drive folder. */
private class DirBackupFolder(val dir: File) : BackupFolder {
    override fun overwrite(name: String, bytes: ByteArray) = File(dir, name).writeBytes(bytes)
    override fun read(name: String): ByteArray? = File(dir, name).takeIf { it.exists() }?.readBytes()
}

@RunWith(RobolectricTestRunner::class)
class BackupWorkerTest {
    private var now = 1_800_000_000_000L
    private lateinit var db: TimbangDatabase
    private lateinit var repo: Repository
    private lateinit var tmp: File
    private lateinit var folder: File
    private val me = Person("me", "Owner", Sex.MALE, LocalDate.of(1990, 1, 1), 175.0, true, null)

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, TimbangDatabase::class.java).allowMainThreadQueries().build()
        tmp = File(ctx.cacheDir, "bk-${System.nanoTime()}").apply { mkdirs() }
        folder = File(tmp, "drive").apply { mkdirs() }
        val store = PreferenceDataStoreFactory.create { File(tmp, "settings.preferences_pb") }
        repo = Repository(db, SettingsStore(store), clock = { now })
    }

    @After fun tearDown() { db.close(); tmp.deleteRecursively() }

    private fun service(open: (String) -> BackupFolder? = { DirBackupFolder(folder) }) = BackupService(repo, open, clock = { now })

    private suspend fun weigh(kg: Double, day: Int) =
        repo.saveWeighIn(WeighIn(kg, 500, LocalDateTime.of(2027, 1, day, 7, 0), now + day * 86_400_000L), me)

    @Test fun writesThenOverwritesSingleFile() = runBlocking {
        repo.upsertPerson(me)
        repo.settings.setBackupTreeUri("content://tree/drive")
        weigh(90.0, 1)
        assertTrue(service().backup().isSuccess)
        weigh(89.5, 2)
        now += 1000
        assertTrue(service().backup().isSuccess)
        val files = folder.listFiles()!!.map { it.name }
        assertEquals(listOf(BackupService.FILE_NAME), files)
        val written = BackupCodec.decode(File(folder, BackupService.FILE_NAME).readText()).getOrThrow()
        assertEquals(listOf(90.0, 89.5), written.readings.map { it.weightKg })
        assertEquals(now, repo.settings.lastBackupMillis.first())
        assertNull(repo.settings.lastBackupError.first())
    }

    @Test fun noFolderRecordsError() = runBlocking {
        assertTrue(service().backup().isFailure)
        assertNotNull(repo.settings.lastBackupError.first())
        assertNull(repo.settings.lastBackupMillis.first())

        repo.settings.setBackupTreeUri("content://tree/gone")
        assertTrue(service(open = { null }).backup().isFailure) // permission lost
        assertTrue(repo.settings.lastBackupError.first()!!.contains("folder", ignoreCase = true))
        assertTrue(folder.listFiles()!!.isEmpty())
    }

    @Test fun peekReadsAnExistingBackupWithoutChangingAnything() = runBlocking {
        repo.settings.setBackupTreeUri("content://tree/drive")
        assertNull(service().peek())
        repo.upsertPerson(me); weigh(90.0, 1)
        service().backup()
        db.clearAllTables()
        val found = service().peek()!!
        assertEquals(listOf("Owner"), found.people.map { it.name })
        assertEquals(1, found.readings.size)
        assertTrue(repo.readings().first().isEmpty())
    }

    @Test fun peekIgnoresAFileThatIsNotABackup() = runBlocking {
        repo.settings.setBackupTreeUri("content://tree/drive")
        File(folder, BackupService.FILE_NAME).writeText("not json")
        assertNull(service().peek())
    }

    /** Drive can accept a write and keep nothing (or a stale copy); each backup is read back to be sure. */
    @Test fun backupThatDoesNotReadBackIsAFailure() = runBlocking {
        repo.upsertPerson(me)
        repo.settings.setBackupTreeUri("content://tree/drive")
        val dropsWrites = object : BackupFolder {
            override fun overwrite(name: String, bytes: ByteArray) {}
            override fun read(name: String): ByteArray? = """{"app": "Timbang", "people": [], "readings": []}""".toByteArray()
        }
        val result = service { dropsWrites }.backup()
        assertTrue(result.isFailure)
        assertEquals("The backup file didn't read back the same; check the folder and try again", repo.settings.lastBackupError.first())
        assertNull(repo.settings.lastBackupMillis.first())
    }

    @Test fun restoreAddsOnlyNewReadings() = runBlocking {
        repo.upsertPerson(me)
        repo.settings.setBackupTreeUri("content://tree/drive")
        weigh(90.0, 1); weigh(89.0, 2)
        service().backup()
        val text = File(folder, BackupService.FILE_NAME).readText()
        val first = repo.readings().first().first()
        repo.delete(first.id)
        assertEquals(Result.success(1), service().restore(text))
        assertEquals(2, repo.readings().first().size)
        assertEquals(Result.success(0), service().restore(text))
    }

    @Test fun restoreRejectsCorruptFileWithoutChanges() = runBlocking {
        repo.upsertPerson(me)
        weigh(90.0, 1)
        val before = repo.readings().first() to repo.people().first()
        assertTrue(service().restore("{ not a backup").isFailure)
        assertTrue(service().restore("""{"app":"Other"}""").isFailure)
        assertEquals(before, repo.readings().first() to repo.people().first())
    }
}
