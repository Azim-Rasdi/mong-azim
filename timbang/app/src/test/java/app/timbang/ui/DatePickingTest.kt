package app.timbang.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.TimeZone

class DatePickingTest {

    @Test
    fun pickerMillisRoundTripInAnyPhoneTimeZone() {
        val old = TimeZone.getDefault()
        try {
            for (zone in listOf("Asia/Kuala_Lumpur", "America/Los_Angeles", "Pacific/Kiritimati", "UTC")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                for (d in listOf(LocalDate.of(1990, 1, 1), LocalDate.of(2027, 6, 1), LocalDate.of(2024, 2, 29))) {
                    assertEquals("$d in $zone", d, pickerMillisToDate(d.toPickerMillis()))
                }
            }
        } finally {
            TimeZone.setDefault(old)
        }
    }

    @Test
    fun pickerMillisAreUtcMidnight() {
        // The Material date picker works in UTC midnights: 1 June 2027 00:00 UTC.
        assertEquals(1_811_808_000_000L, LocalDate.of(2027, 6, 1).toPickerMillis())
        assertEquals(LocalDate.of(2027, 6, 1), pickerMillisToDate(1_811_808_000_000L + 5 * 3_600_000L))
    }
}
