package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * Expected values come from running the reference body-metrics code on invented people.
 * Lean mass = weight − fat − bone (as openScale shows it); muscle % from Janssen et al. (2000).
 */
class BodyCompositionTest {
    private fun check(c: Composition, bmi: Double, fat: Double, lean: Double, bone: Double, water: Double, visceral: Double, bmr: Double, muscle: Double) {
        val tol = 0.01
        assertEquals(bmi, c.bmi!!, tol, "bmi")
        assertEquals(fat, c.bodyFatPct!!, tol, "fat")
        assertEquals(lean, c.leanMassKg!!, tol, "lean")
        assertEquals(bone, c.boneMassKg!!, tol, "bone")
        assertEquals(water, c.bodyWaterPct!!, tol, "water")
        assertEquals(visceral, c.visceralFat!!, tol, "visceral")
        assertEquals(bmr, c.bmrKcal!!, tol, "bmr")
        assertEquals(muscle, c.musclePct!!, tol, "muscle")
    }

    @Test fun matchesReferenceMaleAdult() = check(
        BodyComposition.compute(90.0, 500, 175.0, 35, Sex.MALE),
        29.3878, 30.3676, 59.4756, 3.1936, 49.7175, 20.45, 1779.03, 34.4481)

    @Test fun matchesReferenceFemaleAdult() = check(
        BodyComposition.compute(60.0, 550, 160.0, 40, Sex.FEMALE),
        23.4375, 34.2392, 37.0899, 2.3666, 46.9532, 1.0, 1165.7184, 34.8779)

    @Test fun matchesReferenceChild() = check(
        BodyComposition.compute(40.0, 600, 150.0, 12, Sex.MALE),
        17.7778, 5.0, 36.1821, 1.8179, 73.5, 1.0, 1257.828, 57.7813)

    @Test fun noImpedanceGivesBmiOnly() {
        val c = BodyComposition.compute(90.0, null, 175.0, 35, Sex.MALE)
        assertEquals(29.3878, c.bmi!!, 0.01)
        assertEquals(Composition(c.bmi, null, null, null, null, null, null), c)
    }

    @Test fun missingAgeOrSexGivesBmiOnly() {
        assertNull(BodyComposition.compute(90.0, 500, 175.0, null, Sex.MALE).bodyFatPct)
        assertNull(BodyComposition.compute(90.0, 500, 175.0, 35, null).bodyFatPct)
    }

    @Test fun noHeightGivesNothing() {
        assertEquals(Composition(null, null, null, null, null, null, null),
            BodyComposition.compute(90.0, 500, null, 35, Sex.MALE))
    }
}
