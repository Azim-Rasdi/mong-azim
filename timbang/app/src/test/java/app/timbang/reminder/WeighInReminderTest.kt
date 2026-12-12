package app.timbang.reminder

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.timbang.core.Person
import app.timbang.core.Sex
import app.timbang.core.WeighIn
import app.timbang.data.Repository
import app.timbang.data.SettingsStore
import app.timbang.data.TimbangDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Invented people only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeighInReminderTest {
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private val nineAm = LocalDateTime.of(2027, 2, 15, 9, 0).atZone(zone).toInstant().toEpochMilli()
    private lateinit var db: TimbangDatabase
    private lateinit var settings: SettingsStore
    private lateinit var repo: Repository
    private lateinit var dir: File
    private var notified = 0
    private val me = Person("me", "Owner", Sex.MALE, LocalDate.of(1990, 1, 1), 175.0, true, null)
    private val kid = Person("kid", "Child", Sex.FEMALE, LocalDate.of(2015, 1, 1), 140.0, false, null)

    private fun reminder() = WeighInReminder(repo, settings, notify = { notified++ }, clock = { nineAm }, zone = zone)

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, TimbangDatabase::class.java).allowMainThreadQueries().build()
        dir = File(ctx.cacheDir, "ds-${System.nanoTime()}").apply { mkdirs() }
        settings = SettingsStore(PreferenceDataStoreFactory.create { File(dir, "s.preferences_pb") })
        repo = Repository(db, settings, clock = { nineAm }, zone = zone)
        runBlocking { repo.upsertPerson(me); repo.upsertPerson(kid) }
    }

    @After fun tearDown() { db.close(); dir.deleteRecursively() }

    private suspend fun weigh(p: Person, at: LocalDateTime, kg: Double) =
        repo.saveWeighIn(WeighIn(kg, 500, at, at.atZone(zone).toInstant().toEpochMilli()), p)

    @Test fun offByDefault() = runBlocking {
        reminder().check()
        assertEquals(0, notified)
    }

    @Test fun remindsTheOwnerWhoHasNotWeighedToday() = runBlocking {
        settings.setReminder(true, LocalTime.of(9, 0))
        weigh(me, LocalDateTime.of(2027, 2, 14, 7, 0), 90.0)
        weigh(kid, LocalDateTime.of(2027, 2, 15, 7, 0), 40.0)
        reminder().check()
        assertEquals(1, notified)
    }

    @Test fun silentOnceTheOwnerHasWeighedToday() = runBlocking {
        settings.setReminder(true, LocalTime.of(9, 0))
        weigh(me, LocalDateTime.of(2027, 2, 15, 7, 0), 90.0)
        reminder().check()
        assertEquals(0, notified)
    }

    @Test fun nextRunIsTomorrowAtTheChosenTime() = runBlocking {
        settings.setReminder(true, LocalTime.of(9, 0))
        assertEquals(24 * 3600_000L, reminder().delayToNextMillis())
        settings.setReminder(true, LocalTime.of(9, 30))
        assertEquals(30 * 60_000L, reminder().delayToNextMillis())
    }
}
