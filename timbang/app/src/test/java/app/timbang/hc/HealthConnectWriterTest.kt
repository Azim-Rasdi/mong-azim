package app.timbang.hc

import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.WeightRecord
import app.timbang.core.Composition
import app.timbang.core.HcStatus
import app.timbang.core.Reading
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** Pure mapping tests; invented values. */
class HealthConnectWriterTest {
    private val t = Instant.parse("2027-02-14T23:01:40Z")
    private val bare = Reading("abc", t.toEpochMilli(), 8 * 3600, "me", 90.0, null,
        Composition(29.4, null, null, null, null, null, null), HcStatus.PENDING)
    private val full = bare.copy(impedance = 500,
        composition = Composition(29.4, 30.0, 59.8, 3.2, 50.0, 12.0, 1779.0, 34.0))

    @Test fun weightOnlyWithoutImpedance() {
        val records = recordsFor(bare)
        assertEquals(1, records.size)
        val w = records.single() as WeightRecord
        assertEquals(90.0, w.weight.inKilograms, 1e-9)
        assertEquals(t, w.time)
        assertEquals(ZoneOffset.ofHours(8), w.zoneOffset)
    }

    @Test fun allSixWithComposition() {
        val records = recordsFor(full)
        assertEquals(
            listOf(WeightRecord::class, BodyFatRecord::class, LeanBodyMassRecord::class, BoneMassRecord::class,
                BasalMetabolicRateRecord::class, BodyWaterMassRecord::class),
            records.map { it::class },
        )
        assertEquals(30.0, (records[1] as BodyFatRecord).percentage.value, 1e-9)
        // Health Connect's lean body mass is everything but fat (bone included): 90 × 70%.
        assertEquals(63.0, (records[2] as LeanBodyMassRecord).mass.inKilograms, 1e-9)
        assertEquals(3.2, (records[3] as BoneMassRecord).mass.inKilograms, 1e-9)
        assertEquals(1779.0, (records[4] as BasalMetabolicRateRecord).basalMetabolicRate.inKilocaloriesPerDay, 1e-6)
    }

    @Test fun clientRecordIdsStable() {
        assertEquals(
            listOf("timbang-abc-weight", "timbang-abc-body_fat", "timbang-abc-lean_mass", "timbang-abc-bone_mass",
                "timbang-abc-bmr", "timbang-abc-body_water"),
            recordsFor(full).map { it.metadata.clientRecordId },
        )
        assertEquals(clientRecordIds("abc"), recordsFor(full).map { it.metadata.clientRecordId })
        assertEquals(recordsFor(full).map { it.metadata.clientRecordId }, recordsFor(full).map { it.metadata.clientRecordId })
        recordsFor(full).forEach { assertEquals(1L, it.metadata.clientRecordVersion) }
    }

    @Test fun bodyWaterMassFromPercent() {
        val water = recordsFor(full).filterIsInstance<BodyWaterMassRecord>().single()
        assertEquals(45.0, water.mass.inKilograms, 1e-9)
    }

    @Test fun importSkipsTimbangsOwnRecordsAndMapsTheRest() {
        val other = Metadata.autoRecorded(Device(type = Device.TYPE_SCALE), "other-app-1", 1L)
        val mine = recordsFor(bare)
        val theirs = WeightRecord(t.plusSeconds(3600), null, Mass.kilograms(80.0), other)
        val fat = BodyFatRecord(t.plusSeconds(3600), null, Percentage(25.0), other)
        val (weights, extras) = importInput(
            weights = mine.filterIsInstance<WeightRecord>() + theirs,
            bodyFat = listOf(fat), bone = emptyList(), water = emptyList(), bmr = emptyList(),
            defaultOffset = { ZoneOffset.ofHours(8) },
        )
        val w = weights.single()
        assertEquals(80.0, w.kg, 1e-9)
        assertEquals(t.plusSeconds(3600).toEpochMilli(), w.timeMillis)
        assertEquals(8 * 3600, w.zoneOffsetSeconds)
        assertEquals(25.0, extras.bodyFatPct.single().value, 1e-9)
    }
}
