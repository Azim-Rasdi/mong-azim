package app.timbang.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** The daily "step on the scale" reminder. */
object Reminder {
    val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

    fun shouldRemind(readings: List<Reading>, personId: String, today: LocalDate): Boolean =
        readings.none { it.personId == personId && DashboardStats.localDate(it) == today }

    /** The next time [at] comes round after [now]. */
    fun next(now: ZonedDateTime, at: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(at).atZone(now.zone)
        return if (now.isBefore(today)) today else today.plusDays(1)
    }
}
