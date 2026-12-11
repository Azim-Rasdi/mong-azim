package app.timbang.core

enum class Sex { MALE, FEMALE }

/** Body composition derived from one weigh-in. A field is null when it can't be computed. */
data class Composition(
    val bmi: Double?,
    val bodyFatPct: Double?,
    val leanMassKg: Double?,
    val boneMassKg: Double?,
    val bodyWaterPct: Double?,
    val visceralFat: Double?,
    val bmrKcal: Double?,
)
