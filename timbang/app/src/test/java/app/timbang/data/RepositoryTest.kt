package app.timbang.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.timbang.core.Backup
import app.timbang.core.BodyComposition
import app.timbang.core.HcImport
import app.timbang.core.HcStatus
import app.timbang.core.Person
import app.timbang.core.Sex
import app.timbang.core.WeighIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Invented people only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoryTest {
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private val now = LocalDateTime.of(2027, 2, 15, 7, 2).atZone(zone).toInstant().toEpochMilli()
    private lateinit var db: TimbangDatabase
    private lateinit var repo: Repository
    private lateinit var dir: File

    private val me = Person("me", "Owner", Sex.MALE, LocalDate.of(1990, 1, 1), 175.0, true, null)
    private val kid = Person("kid", "Child", Sex.FEMALE, LocalDate.of(2015, 1, 1), 140.0, false, null)
    private val weighIn = WeighIn(90.0, 500, LocalDateTime.of(2027, 2, 15, 7, 1), now)

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, TimbangDatabase::class.java).allowMainThreadQueries().build()
        dir = File(ctx.cacheDir, "ds-${System.nanoTime()}").apply { mkdirs() }
        val store = PreferenceDataStoreFactory.create { File(dir, "settings.preferences_pb") }
        repo = Repository(db, SettingsStore(store), clock = { now }, zone = zone)
    }

    @After fun tearDown() { db.close(); dir.deleteRecursively() }

    @Test fun saveWeighInComputesComposition() = runBlocking {
        repo.upsertPerson(me)
        val r = repo.saveWeighIn(weighIn, me)
        assertEquals(BodyComposition.compute(90.0, 500, 175.0, 37, Sex.MALE), r.composition)
        assertEquals(HcStatus.PENDING, r.hcStatus)
        assertEquals(now, r.timeMillis)
        assertEquals(8 * 3600, r.zoneOffsetSeconds)
        assertEquals(listOf(r), repo.readings().first())
        assertEquals(listOf(r), repo.pendingHc())
    }

    @Test fun saveForFamilyIsNotSent() = runBlocking {
        repo.upsertPerson(kid)
        val r = repo.saveWeighIn(weighIn.copy(weightKg = 33.0), kid)
        assertEquals(HcStatus.NOT_SENT, r.hcStatus)
        assertEquals(emptyList<Any>(), repo.pendingHc())
        val unknown = repo.saveWeighIn(weighIn.copy(scaleTime = weighIn.scaleTime.plusDays(1)), null)
        assertEquals(HcStatus.NOT_SENT, unknown.hcStatus)
        assertNull(unknown.composition.bmi)
    }

    @Test fun assignToMeMakesPending() = runBlocking {
        repo.upsertPerson(me); repo.upsertPerson(kid)
        val r = repo.saveWeighIn(weighIn, kid)
        repo.assign(r.id, "me")
        val after = repo.readings().first().single()
        assertEquals("me", after.personId)
        assertEquals(HcStatus.PENDING, after.hcStatus)
        assertEquals(BodyComposition.compute(90.0, 500, 175.0, 37, Sex.MALE), after.composition)
        repo.assign(r.id, "kid")
        assertEquals(HcStatus.NOT_SENT, repo.readings().first().single().hcStatus)
        repo.setHcStatus(r.id, HcStatus.FAILED)
        assertEquals(HcStatus.FAILED, repo.readings().first().single().hcStatus)
        repo.delete(r.id)
        assertEquals(emptyList<Any>(), repo.readings().first())
    }

    @Test fun restoreDoesNotDuplicate() = runBlocking {
        repo.upsertPerson(me)
        repo.settings.setScaleAddress("00:11:22:33:44:55")
        val r = repo.saveWeighIn(weighIn, me)
        val snap = repo.snapshot()
        assertEquals("00:11:22:33:44:55", snap.scaleAddress)
        assertEquals("2027-02-15T07:02+08:00", snap.backupTime)
        val other = r.copy(id = "other", timeMillis = r.timeMillis + 86_400_000)
        repo.restore(Backup(backupTime = "x", scaleAddress = null, people = listOf(me, kid), readings = listOf(r, other)))
        assertEquals(listOf("other", r.id).sorted(), repo.readings().first().map { it.id }.sorted())
        assertEquals(setOf(me, kid), repo.people().first().toSet())
        assertEquals("00:11:22:33:44:55", repo.settings.scaleAddress.first())
    }

    /** A 0.1.0 backup stored lean as weight − fat and had no muscle %: restore recalculates from weight and impedance. */
    @Test fun restoreRecalculatesBodyComposition() = runBlocking {
        val fresh = BodyComposition.compute(90.0, 500, 175.0, 37, Sex.MALE)
        val old = repo.saveWeighIn(weighIn, me).let { r ->
            r.copy(composition = r.composition.copy(leanMassKg = 63.0, musclePct = null), hcStatus = HcStatus.WRITTEN)
        }
        val family = old.copy(id = "family", personId = "kid", hcStatus = HcStatus.NOT_SENT)
        val nobody = old.copy(id = "nobody", personId = null, hcStatus = HcStatus.NOT_SENT)
        repo.delete(old.id)
        repo.restore(Backup(backupTime = "x", scaleAddress = null, people = listOf(me, kid), readings = listOf(old, family, nobody)))
        val byId = repo.readings().first().associateBy { it.id }
        assertEquals(fresh, byId.getValue(old.id).composition)
        assertEquals(HcStatus.WRITTEN, byId.getValue(old.id).hcStatus) // Health Connect state is kept as it was
        assertEquals(BodyComposition.compute(90.0, 500, 140.0, 12, Sex.FEMALE), byId.getValue("family").composition)
        assertEquals(BodyComposition.compute(90.0, 500, null, null, null), byId.getValue("nobody").composition)
    }

    /** Restoring into a phone that already has people keeps them; the backup's people are added or updated. */
    @Test fun restoreKeepsPeopleOnlyOnThePhone() = runBlocking {
        repo.upsertPerson(kid)
        repo.restore(Backup(backupTime = "x", scaleAddress = null, people = listOf(me), readings = emptyList()))
        assertEquals(setOf("me", "kid"), repo.people().first().map { it.id }.toSet())
    }

    @Test fun onlyOneHealthConnectPerson() = runBlocking {
        repo.upsertPerson(me)
        repo.upsertPerson(kid.copy(sendsToHealthConnect = true))
        val byId = repo.people().first().associateBy { it.id }
        assertEquals(false, byId.getValue("me").sendsToHealthConnect)
        assertEquals(true, byId.getValue("kid").sendsToHealthConnect)
    }

    private val hcWeight = HcImport.Weight("w1", now - 86_400_000L, 8 * 3600, 91.0)
    private val hcFat = HcImport.Extras(bodyFatPct = listOf(HcImport.Value(now - 86_400_000L, 30.0)))

    @Test fun importFromHealthConnectAddsTheOwnersReadingsOnce() = runBlocking {
        repo.upsertPerson(me); repo.upsertPerson(kid)
        assertEquals(1, repo.importFromHealthConnect(listOf(hcWeight), hcFat))
        assertEquals(0, repo.importFromHealthConnect(listOf(hcWeight), hcFat))
        val r = repo.readings().first().single()
        assertEquals("me", r.personId)
        assertEquals(HcStatus.IMPORTED, r.hcStatus)
        assertEquals(30.0, r.composition.bodyFatPct!!, 1e-9)
        assertEquals(emptyList<Any>(), repo.pendingHc()) // never written back
    }

    @Test fun importedReadingKeepsItsBodyFatWhenMovedOrRestored() = runBlocking {
        repo.upsertPerson(me); repo.upsertPerson(kid)
        repo.importFromHealthConnect(listOf(hcWeight), hcFat)
        val id = repo.readings().first().single().id
        repo.assign(id, "kid")
        repo.assign(id, "me")
        var r = repo.readings().first().single()
        assertEquals(30.0, r.composition.bodyFatPct!!, 1e-9)
        assertEquals(HcStatus.IMPORTED, r.hcStatus)
        assertEquals(emptyList<Any>(), repo.pendingHc())
        val backup = repo.snapshot()
        repo.delete(id)
        repo.restore(backup)
        r = repo.readings().first().single()
        assertEquals(30.0, r.composition.bodyFatPct!!, 1e-9)
        assertEquals(HcStatus.IMPORTED, r.hcStatus)
    }
}
