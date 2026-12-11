package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** Invented people only. */
class PersonAssignerTest {
    private fun person(id: String, birth: LocalDate? = null) =
        Person(id, id, Sex.MALE, birth, 170.0, sendsToHealthConnect = false, goal = null)

    private val adult = person("adult")
    private val teen = person("teen")
    private val other = person("other")
    private val people = listOf(adult, teen, other)
    private val latest = mapOf("adult" to 90.0, "teen" to 48.0, "other" to 62.0)

    @Test fun withinTenKgOfLatestWeight() = assertEquals(adult, PersonAssigner.guess(97.5, people, latest))

    @Test fun boundsInclusive() {
        assertEquals(adult, PersonAssigner.guess(100.0, people, latest))
        assertEquals(adult, PersonAssigner.guess(80.0, people, latest))
    }

    @Test fun moreThanTenKgAwayIsNobody() = assertNull(PersonAssigner.guess(100.1, people, latest))

    @Test fun twoPeopleCloseReturnsNull() = assertNull(PersonAssigner.guess(55.0, people, latest))

    @Test fun someoneWithNoWeighInsIsNeverGuessed() = assertNull(PersonAssigner.guess(70.0, listOf(person("new")), emptyMap()))

    @Test fun latestWeightIsTheMostRecentReadingPerPerson() {
        fun r(id: String, t: Long, p: String?, kg: Double) =
            Reading(id, t, 0, p, kg, null, Composition(null, null, null, null, null, null, null), HcStatus.NOT_SENT)
        val readings = listOf(r("a", 3, "adult", 88.0), r("b", 1, "adult", 95.0), r("c", 2, "teen", 47.0), r("d", 9, null, 60.0))
        assertEquals(mapOf("adult" to 88.0, "teen" to 47.0), PersonAssigner.latestWeights(readings))
    }

    @Test fun ageOnBirthday() {
        val p = person("p", LocalDate.of(1990, 6, 15))
        assertEquals(35, p.ageOn(LocalDate.of(2026, 6, 14)))
        assertEquals(36, p.ageOn(LocalDate.of(2026, 6, 15)))
        assertEquals(36, p.ageOn(LocalDate.of(2026, 6, 16)))
    }

    @Test fun ageNullWithoutBirthDate() = assertNull(adult.ageOn(LocalDate.of(2026, 1, 1)))
}
