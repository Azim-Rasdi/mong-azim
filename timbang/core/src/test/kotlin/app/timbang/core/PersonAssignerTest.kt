package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** Invented people only. */
class PersonAssignerTest {
    private fun person(id: String, min: Double, max: Double, birth: LocalDate? = null) =
        Person(id, id, Sex.MALE, birth, 170.0, min, max, sendsToHealthConnect = false, goal = null)

    private val adult = person("adult", 70.0, 110.0)
    private val teen = person("teen", 35.0, 60.0)
    private val other = person("other", 50.0, 75.0)

    @Test fun uniqueRangeMatch() = assertEquals(adult, PersonAssigner.guess(90.0, listOf(adult, teen, other)))

    @Test fun overlapReturnsNull() = assertNull(PersonAssigner.guess(55.0, listOf(adult, teen, other)))

    @Test fun noMatchReturnsNull() = assertNull(PersonAssigner.guess(20.0, listOf(adult, teen)))

    @Test fun boundsInclusive() {
        assertEquals(teen, PersonAssigner.guess(35.0, listOf(adult, teen)))
        assertEquals(adult, PersonAssigner.guess(110.0, listOf(adult, teen)))
    }

    @Test fun ageOnBirthday() {
        val p = person("p", 0.0, 1.0, LocalDate.of(1990, 6, 15))
        assertEquals(35, p.ageOn(LocalDate.of(2026, 6, 14)))
        assertEquals(36, p.ageOn(LocalDate.of(2026, 6, 15)))
        assertEquals(36, p.ageOn(LocalDate.of(2026, 6, 16)))
    }

    @Test fun ageNullWithoutBirthDate() = assertNull(adult.ageOn(LocalDate.of(2026, 1, 1)))
}
