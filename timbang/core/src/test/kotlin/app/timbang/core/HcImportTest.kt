package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

class HcImportTest {
    private val t0 = 1_780_000_000_000L
    private val min = 60_000L
    private val owner = Person("p1", "Sam", Sex.MALE, LocalDate.of(1990, 1, 1), 175.0, true, null)

    private fun w(id: String, at: Long, kg: Double) = HcImport.Weight(id, at, 28_800, kg)
    private fun reading(id: String, at: Long, kg: Double) = Reading(
        id, at, 28_800, "p1", kg, 500, Composition(null, null, null, null, null, null, null), HcStatus.WRITTEN,
    )

    @Test fun weightBecomesAnImportedReadingForTheOwner() {
        val r = HcImport.plan(listOf(w("a", t0, 80.0)), HcImport.Extras(), emptyList(), owner).single()
        assertEquals("hc-a", r.id)
        assertEquals("p1", r.personId)
        assertEquals(80.0, r.weightKg)
        assertEquals(HcStatus.IMPORTED, r.hcStatus)
        assertNull(r.impedance)
        assertEquals(26.1, r.composition.bmi!!, 0.05)
    }

    @Test fun compositionWrittenAtTheSameTimeIsAttached() {
        val extras = HcImport.Extras(
            bodyFatPct = listOf(HcImport.Value(t0 + 30_000, 25.0)),
            boneKg = listOf(HcImport.Value(t0, 3.0)),
            waterKg = listOf(HcImport.Value(t0, 44.0)),
            bmrKcal = listOf(HcImport.Value(t0, 1700.0), HcImport.Value(t0 + 10 * min, 1800.0)),
        )
        val c = HcImport.plan(listOf(w("a", t0, 80.0)), extras, emptyList(), owner).single().composition
        assertEquals(25.0, c.bodyFatPct)
        assertEquals(3.0, c.boneMassKg)
        assertEquals(55.0, c.bodyWaterPct!!, 1e-9)
        assertEquals(1700.0, c.bmrKcal)
        assertEquals(57.0, c.leanMassKg!!, 1e-9) // 80 - 20 fat - 3 bone
    }

    @Test fun compositionFarFromTheWeighInIsNotAttached() {
        val extras = HcImport.Extras(bodyFatPct = listOf(HcImport.Value(t0 + 3 * min, 25.0)))
        assertNull(HcImport.plan(listOf(w("a", t0, 80.0)), extras, emptyList(), owner).single().composition.bodyFatPct)
    }

    @Test fun weighInAlreadyInTimbangIsSkipped() {
        // e.g. openScale also wrote the same Mi Scale weigh-in to Health Connect
        val existing = listOf(reading("x", t0 + 2 * min, 80.1))
        assertEquals(emptyList<Reading>(), HcImport.plan(listOf(w("a", t0, 80.0)), HcImport.Extras(), existing, owner))
    }

    @Test fun importingTwiceAddsNothing() {
        val first = HcImport.plan(listOf(w("a", t0, 80.0)), HcImport.Extras(), emptyList(), owner)
        assertEquals(emptyList<Reading>(), HcImport.plan(listOf(w("a", t0, 80.0)), HcImport.Extras(), first, owner))
    }

    @Test fun sameWeighInFromTwoAppsIsImportedOnce() {
        val out = HcImport.plan(listOf(w("a", t0, 80.0), w("b", t0 + min, 80.0), w("c", t0 + 60 * min, 79.0)), HcImport.Extras(), emptyList(), owner)
        assertEquals(listOf("hc-a", "hc-c"), out.map { it.id })
    }

    @Test fun differentWeightAtTheSameTimeIsAnotherPerson() {
        val out = HcImport.plan(listOf(w("a", t0, 80.0)), HcImport.Extras(), listOf(reading("x", t0, 55.0)), owner)
        assertEquals(1, out.size)
    }

    @Test fun withoutAnOwnerReadingsAreUnassigned() {
        val r = HcImport.plan(listOf(w("a", t0, 80.0)), HcImport.Extras(), emptyList(), null).single()
        assertNull(r.personId)
        assertNull(r.composition.bmi)
    }
}
