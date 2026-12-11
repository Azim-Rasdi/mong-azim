package app.timbang.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Phones that installed 0.1.0 or 0.1.1 keep their data when they update. Invented people only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    private val people010 = "CREATE TABLE IF NOT EXISTS `people` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `sex` TEXT, " +
        "`birthDate` TEXT, `heightCm` REAL, `minKg` REAL NOT NULL, `maxKg` REAL NOT NULL, `sendsToHealthConnect` INTEGER NOT NULL, " +
        "`goalStartDate` TEXT, `goalStartKg` REAL, `goalKg` REAL, `goalDate` TEXT, PRIMARY KEY(`id`))"

    private fun readings(muscle: Boolean) = "CREATE TABLE IF NOT EXISTS `readings` (`id` TEXT NOT NULL, `timeMillis` INTEGER NOT NULL, " +
        "`zoneOffsetSeconds` INTEGER NOT NULL, `personId` TEXT, `weightKg` REAL NOT NULL, `impedance` INTEGER, `bmi` REAL, " +
        "`bodyFatPct` REAL, `leanMassKg` REAL, `boneMassKg` REAL, `bodyWaterPct` REAL, `visceralFat` REAL, `bmrKcal` REAL, " +
        (if (muscle) "`musclePct` REAL, " else "") + "`hcStatus` TEXT NOT NULL, PRIMARY KEY(`id`))"

    /** A database file exactly as an installed release left it (both called themselves version 1). */
    private fun oldDatabase(name: String, muscle: Boolean, hash: String) {
        ctx.getDatabasePath(name).parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(ctx.getDatabasePath(name), null).use { db ->
            db.execSQL(readings(muscle))
            db.execSQL(people010)
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '$hash')")
            db.execSQL("INSERT INTO people VALUES ('p1', 'Owner', 'MALE', '1990-01-01', 175.0, 75.0, 105.0, 1, NULL, NULL, NULL, NULL)")
            val muscleValue = if (muscle) "34.4, " else ""
            // Lean was weight − fat in 0.1.0 (63.0) and weight − fat − bone in 0.1.1 (59.8).
            val lean = if (muscle) 59.8 else 63.0
            db.execSQL("INSERT INTO readings VALUES ('r1', 1800000000000, 28800, 'p1', 90.0, 500, 29.4, 30.0, $lean, 3.2, 50.0, 12.0, 1779.0, $muscleValue'WRITTEN')")
            db.version = 1
        }
    }

    private fun check(name: String, muscle: Double?) = runBlocking {
        val db = TimbangDatabase.open(ctx, name)
        try {
            val dao = db.dao()
            val r = dao.reading("r1")!!.toReading()
            assertEquals(90.0, r.weightKg, 1e-9)
            assertEquals(59.8, r.composition.leanMassKg!!, 1e-9)
            assertEquals(muscle, r.composition.musclePct)
            val p = dao.person("p1")!!.toPerson()
            assertEquals(75.0, p.minKg!!, 1e-9)
            assertEquals(105.0, p.maxKg!!, 1e-9)
            // And the new layout takes a person without a range.
            dao.upsertPerson(PersonEntity.from(p.copy(id = "p2", minKg = null, maxKg = null)))
            assertNull(dao.person("p2")!!.toPerson().minKg)
            assertEquals(2, dao.people().first().size)
        } finally {
            db.close()
        }
    }

    @Test fun from010() {
        oldDatabase("from010.db", muscle = false, hash = "71eea21dad21586e9f8d4e4eb476aef0")
        check("from010.db", muscle = null)
    }

    @Test fun from011() {
        oldDatabase("from011.db", muscle = true, hash = "e34559617d794622c954ccedc466dc30")
        check("from011.db", muscle = 34.4)
    }
}
