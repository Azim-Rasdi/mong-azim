package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.OffsetDateTime

class ReadingsCsvTest {
    private fun r(id: String, time: String, person: String?, kg: Double, c: Composition) =
        OffsetDateTime.parse(time).let { Reading(id, it.toInstant().toEpochMilli(), it.offset.totalSeconds, person, kg, null, c, HcStatus.NOT_SENT) }

    @Test fun headerAndRowsOldestFirstWithNames() {
        val none = Composition(null, null, null, null, null, null, null)
        val csv = ReadingsCsv.build(
            listOf(
                r("b", "2027-01-02T07:00+08:00", null, 33.25, none),
                r("a", "2027-01-01T07:00+08:00", "p", 90.0, Composition(29.39, 30.1, 59.71, 3.19, 49.7, 20.0, 1779.0, 34.45)),
            ),
            mapOf("p" to "Owner, Jr."),
        )
        assertEquals(
            """
            time,person,weight_kg,bmi,body_fat_pct,lean_mass_kg,bone_mass_kg,body_water_pct,visceral_fat,bmr_kcal,muscle_pct,health_connect
            2027-01-01T07:00+08:00,"Owner, Jr.",90.00,29.39,30.10,59.71,3.19,49.70,20.00,1779.00,34.45,not_sent
            2027-01-02T07:00+08:00,,33.25,,,,,,,,,not_sent
            """.trimIndent() + "\n",
            csv,
        )
    }
}
