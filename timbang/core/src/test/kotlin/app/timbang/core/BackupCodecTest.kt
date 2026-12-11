package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.OffsetDateTime

/** Invented people and readings only. */
class BackupCodecTest {
    private val owner = Person(
        "p1", "Owner", Sex.MALE, LocalDate.of(1990, 3, 4), 172.0, 70.0, 110.0, sendsToHealthConnect = true,
        goal = Goal(LocalDate.of(2026, 12, 7), 100.0, 85.0, LocalDate.of(2027, 6, 1)),
    )
    private val child = Person("p2", "Child", null, null, null, 20.0, 45.0, sendsToHealthConnect = false, goal = null)

    private fun reading(id: String, time: String, person: String?, kg: Double, full: Boolean = true): Reading {
        val t = OffsetDateTime.parse(time)
        return Reading(
            id, t.toInstant().toEpochMilli(), t.offset.totalSeconds, person, kg, if (full) 512 else null,
            if (full) Composition(30.1, 28.2, 67.2, 3.1, 52.4, 12.0, 1900.5, 33.3) else Composition(null, null, null, null, null, null, null),
            if (full) HcStatus.WRITTEN else HcStatus.NOT_SENT,
        )
    }

    private val r1 = reading("r1", "2027-01-02T07:01:40+08:00", "p1", 97.65)
    private val r2 = reading("r2", "2027-01-03T06:59:00.250+08:00", null, 33.2, full = false)
    private val backup = Backup(
        backupTime = "2027-01-03T23:00:00+08:00", scaleAddress = "00:11:22:33:44:55",
        people = listOf(owner, child), readings = listOf(r2, r1),
    )

    @Test fun roundTrip() {
        val decoded = BackupCodec.decode(BackupCodec.encode(backup)).getOrThrow()
        assertEquals(backup.copy(readings = listOf(r1, r2)), decoded)
    }

    @Test fun rangeNotSetYetRoundTrips() {
        val b = backup.copy(people = listOf(child.copy(minKg = null, maxKg = null)), readings = emptyList())
        val text = BackupCodec.encode(b)
        assertTrue(text.contains("\"weight_range_kg\": []") || text.contains("\"weight_range_kg\":[]"), text)
        assertEquals(b, BackupCodec.decode(text).getOrThrow())
    }

    @Test fun fieldNamesMatchSpec() {
        val json = BackupCodec.encode(backup)
        for (name in listOf("\"app\"", "\"backup_time\"", "\"scale\"", "\"address\"", "\"birth_date\"", "\"height_cm\"",
            "\"weight_range_kg\"", "\"health_connect\"", "\"start_kg\"", "\"goal_date\"", "\"weight_kg\"",
            "\"impedance_ohm\"", "\"body_fat_pct\"", "\"lean_mass_kg\"", "\"bone_mass_kg\"", "\"body_water_pct\"",
            "\"visceral_fat\"", "\"bmr_kcal\"", "\"muscle_pct\"")) {
            assertTrue(json.contains(name), "missing $name")
        }
        assertTrue(json.contains("\"2027-01-02T07:01:40+08:00\""), "time should be local with offset")
    }

    @Test fun readingsOldestFirst() {
        val json = BackupCodec.encode(backup)
        assertTrue(json.indexOf("\"r1\"") < json.indexOf("\"r2\""))
    }

    @Test fun decodeRejectsForeignFile() {
        assertTrue(BackupCodec.decode("""{"app":"Other"}""").isFailure)
        val newer = BackupCodec.encode(backup).replace("\"version\": 1", "\"version\": 99")
        assertTrue(newer.contains("\"version\": 99"))
        assertTrue(BackupCodec.decode(newer).isFailure)
    }

    @Test fun decodeRejectsGarbage() {
        assertTrue(BackupCodec.decode("not json").isFailure)
        assertTrue(BackupCodec.decode("").isFailure)
        assertTrue(BackupCodec.decode("""{"app":"Timbang","readings":[{"id":1}]}""").isFailure)
    }

    @Test fun mergeSkipsExisting() {
        val changed = r1.copy(weightKg = 1.0)
        val merged = BackupCodec.merge(existing = listOf(r1), incoming = listOf(changed, r2))
        assertEquals(listOf(r1, r2), merged)
    }
}
