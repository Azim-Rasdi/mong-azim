package app.timbang.ui

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.timbang.core.HcStatus
import app.timbang.core.MiScalePacket
import app.timbang.core.Person
import app.timbang.core.Sex
import app.timbang.core.WeighIn
import app.timbang.data.Repository
import app.timbang.data.SettingsStore
import app.timbang.data.TimbangDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger

/** Invented people; a fake scale feeds packets. */
@RunWith(RobolectricTestRunner::class)
class MainViewModelTest {
    private lateinit var db: TimbangDatabase
    private lateinit var repo: Repository
    private lateinit var tmp: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val scale = MutableSharedFlow<MiScalePacket>(extraBufferCapacity = 16)
    private val syncs = AtomicInteger()
    private val backups = AtomicInteger()
    private val address = "00:11:22:33:44:55"

    private val me = Person("me", "Owner", Sex.MALE, LocalDate.of(1990, 1, 1), 175.0, true, null)
    private val kid = Person("kid", "Child", Sex.FEMALE, LocalDate.of(2015, 1, 1), 140.0, false, null)

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, TimbangDatabase::class.java).build()
        tmp = File(ctx.cacheDir, "vm-${System.nanoTime()}").apply { mkdirs() }
        repo = Repository(db, SettingsStore(PreferenceDataStoreFactory.create { File(tmp, "s.preferences_pb") }))
        runBlocking {
            repo.settings.setScaleAddress(address); repo.upsertPerson(me); repo.upsertPerson(kid)
            // Last week's weigh-ins: new weights are matched against these.
            earlier = listOf(weighedBefore(92.0, me, days = 7), weighedBefore(34.0, kid, days = 7)).map { it.id }.toSet()
        }
    }

    private var earlier = emptySet<String>()

    private suspend fun weighedBefore(kg: Double, p: Person, days: Long) = repo.saveWeighIn(
        WeighIn(kg, 500, LocalDateTime.of(2027, 2, 15, 7, 0).minusDays(days), System.currentTimeMillis() - days * 86_400_000L), p,
    )

    /** Readings saved during the test (last week's are left out). */
    private suspend fun newReadings(atLeast: Int = 1) =
        withTimeout(5_000) { repo.readings().first { rs -> rs.count { it.id !in earlier } >= atLeast } }.filter { it.id !in earlier }

    @After fun tearDown() { scope.cancel(); db.close(); tmp.deleteRecursively() }

    private var checked: Result<Unit> = Result.success(Unit)

    private fun viewModel() = MainViewModel(
        repo = repo,
        packets = { a -> assertEquals(address, a); scale },
        syncHealthConnect = { syncs.incrementAndGet() },
        backupNow = { backups.incrementAndGet() },
        backupAndCheck = { checked.also { checks.incrementAndGet() } },
        peekBackup = { found },
    )
    private val checks = AtomicInteger()
    private var found: app.timbang.core.Backup? = null

    /** A stable packet with impedance, as the scale sends at the end of a weigh-in. */
    private fun stable(kg: Double, minute: Int = 1) = MiScalePacket(kg, 500, stabilized = true, removed = false,
        scaleTime = java.time.LocalDateTime.of(2027, 2, 15, 7, minute))

    private suspend fun startListening(vm: MainViewModel) {
        scope.launch { vm.listen() }
        withTimeout(5_000) { scale.subscriptionCount.first { it > 0 } }
    }

    @Test fun stableReadingSavesAndSyncs(): Unit = runBlocking {
        val vm = viewModel()
        startListening(vm)
        scale.emit(MiScalePacket(91.0, null, stabilized = false, removed = false, scaleTime = stable(0.0).scaleTime))
        scale.emit(stable(90.0))
        val saved = newReadings().single()
        assertEquals("me", saved.personId)
        assertEquals(HcStatus.PENDING, saved.hcStatus)
        withTimeout(5_000) { vm.session.first { it.phase == Phase.DONE } }
        assertEquals(saved, vm.session.value.last)
        assertEquals(90.0, vm.session.value.live!!, 1e-9)
        withTimeout(5_000) { while (syncs.get() == 0 || backups.get() == 0) kotlinx.coroutines.delay(10) }
    }

    @Test fun ambiguousWeightAsksForPerson(): Unit = runBlocking {
        earlier = earlier + weighedBefore(84.0, kid, days = 1).id // now within 10 kg of the owner's 92 too
        val vm = viewModel()
        startListening(vm)
        scale.emit(stable(88.0))
        val asking = withTimeout(5_000) { vm.session.first { it.needsPerson } }
        assertEquals(88.0, asking.pendingKg!!, 1e-9)
        assertTrue(repo.readings().first().all { it.id in earlier })
        vm.choosePerson("kid")
        val saved = newReadings().single()
        assertEquals("kid", saved.personId)
        assertEquals(HcStatus.NOT_SENT, saved.hcStatus)
        withTimeout(5_000) { vm.session.first { !it.needsPerson && it.last != null } }
    }

    @Test fun familyReadingNotSent(): Unit = runBlocking {
        val vm = viewModel()
        startListening(vm)
        scale.emit(stable(33.0))
        val saved = newReadings().single()
        assertEquals("kid", saved.personId)
        assertEquals(HcStatus.NOT_SENT, saved.hcStatus)
        assertTrue(repo.pendingHc().none { it.id == saved.id })
        withTimeout(5_000) { while (backups.get() == 0) kotlinx.coroutines.delay(10) }
    }

    /** The scale keeps re-broadcasting its last result; listening again (tab switch, reopen) must not save it twice. */
    @Test fun relistenDoesNotDuplicate(): Unit = runBlocking {
        val vm = viewModel()
        val first = scope.launch { vm.listen() }
        withTimeout(5_000) { scale.subscriptionCount.first { it > 0 } }
        scale.emit(stable(90.0))
        newReadings()
        first.cancel()
        withTimeout(5_000) { scale.subscriptionCount.first { it == 0 } }

        val reopened = viewModel() // a new screen after the app was closed
        startListening(reopened)
        scale.emit(stable(90.0))
        scale.emit(stable(90.0))
        kotlinx.coroutines.delay(500)
        assertEquals(1, newReadings().size)

        scale.emit(stable(89.6, minute = 9)) // a real new weigh-in is still saved
        newReadings(atLeast = 2)
    }

    private val results = kotlinx.coroutines.channels.Channel<FolderCheck>(4)
    private suspend fun result() = withTimeout(5_000) { results.receive() }

    @Test fun choosingAnEmptyFolderBacksUpAndChecks(): Unit = runBlocking {
        val vm = viewModel()
        vm.chooseBackupFolder("content://tree/drive") { results.trySend(it) }
        assertEquals(FolderCheck.Saved, result())
        assertEquals("content://tree/drive", repo.settings.backupTreeUri.first())

        checked = Result.failure(IllegalStateException("nope"))
        vm.chooseBackupFolder("content://tree/other") { results.trySend(it) }
        assertEquals(FolderCheck.Failed("nope"), result())
    }

    /** A folder that already holds a backup is never overwritten without asking. */
    @Test fun aFolderWithABackupAsksFirst(): Unit = runBlocking {
        val backup = repo.snapshot().copy(people = listOf(me.copy(id = "old", name = "From backup")))
        found = backup
        val vm = viewModel()
        vm.chooseBackupFolder("content://tree/drive") { results.trySend(it) }
        assertEquals(FolderCheck.Found(backup), result())
        assertEquals(0, checks.get())

        vm.useFoundBackup(backup, restore = true) { results.trySend(it) }
        assertEquals(FolderCheck.Saved, result())
        assertTrue(repo.people().first().any { it.id == "old" })
        assertEquals(1, checks.get())
    }

    @Test fun startingNewLeavesThePhoneAsItIs(): Unit = runBlocking {
        val backup = repo.snapshot().copy(people = listOf(me.copy(id = "old", name = "From backup")))
        val vm = viewModel()
        vm.useFoundBackup(backup, restore = false) { results.trySend(it) }
        assertEquals(FolderCheck.Saved, result())
        assertTrue(repo.people().first().none { it.id == "old" })
        assertEquals(1, checks.get())
    }

    @Test fun moreThanTenKgFromEveryoneAsks(): Unit = runBlocking {
        val vm = viewModel()
        startListening(vm)
        scale.emit(stable(60.0)) // 32 kg from the owner, 26 kg from the child
        withTimeout(5_000) { vm.session.first { it.needsPerson } }
    }

    @Test fun matchFollowsTheLatestWeight(): Unit = runBlocking {
        earlier = earlier + weighedBefore(84.0, me, days = 1).id // the owner has lost weight since last week
        val vm = viewModel()
        startListening(vm)
        scale.emit(stable(76.0)) // 16 kg under last week, but within 10 of yesterday
        assertEquals("me", newReadings().single().personId)
    }
}
