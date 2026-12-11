package app.timbang.core

import java.time.LocalDate
import java.time.Period

enum class Sex { MALE, FEMALE }

/** Body composition derived from one weigh-in. A field is null when it can't be computed. */
data class Composition(
    val bmi: Double?,
    val bodyFatPct: Double?,
    /** Weight minus fat minus bone, as openScale shows it. */
    val leanMassKg: Double?,
    val boneMassKg: Double?,
    val bodyWaterPct: Double?,
    val visceralFat: Double?,
    val bmrKcal: Double?,
    /** Skeletal muscle as a share of body weight. */
    val musclePct: Double? = null,
)

/** A weight goal: from [startKg] on [startDate] to [goalKg] by [goalDate]. */
data class Goal(val startDate: LocalDate, val startKg: Double, val goalKg: Double, val goalDate: LocalDate)

/**
 * Someone who uses the scale. Readings in [minKg]..[maxKg] are guessed to be theirs.
 * No range yet means it is set from their first weigh-in (see [withRangeFrom]).
 */
data class Person(
    val id: String,
    val name: String,
    val sex: Sex?,
    val birthDate: LocalDate?,
    val heightCm: Double?,
    val minKg: Double?,
    val maxKg: Double?,
    val sendsToHealthConnect: Boolean,
    val goal: Goal?,
) {
    fun ageOn(date: LocalDate): Int? = birthDate?.let { Period.between(it, date).years }
}

enum class HcStatus { PENDING, WRITTEN, NOT_SENT, FAILED }

/** One stored weigh-in. [zoneOffsetSeconds] is the phone's offset when it was taken. */
data class Reading(
    val id: String,
    val timeMillis: Long,
    val zoneOffsetSeconds: Int,
    val personId: String?,
    val weightKg: Double,
    val impedance: Int?,
    val composition: Composition,
    val hcStatus: HcStatus,
)
