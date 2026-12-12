package app.timbang.core

import kotlin.math.abs

/**
 * Turns weigh-ins other apps wrote to Health Connect into Timbang readings, without duplicating
 * weigh-ins Timbang already has (the same scale reading often reaches Health Connect via openScale or Zepp Life).
 */
object HcImport {
    /** Body composition counts as part of a weigh-in if it was recorded this close to it. */
    const val ATTACH_MS = 60_000L
    /** Two weigh-ins this close in time and weight are the same one. */
    const val SAME_MS = 5 * 60_000L
    const val SAME_KG = 0.2

    data class Weight(val id: String, val timeMillis: Long, val zoneOffsetSeconds: Int, val kg: Double)
    data class Value(val timeMillis: Long, val value: Double)
    data class Extras(
        val bodyFatPct: List<Value> = emptyList(),
        val boneKg: List<Value> = emptyList(),
        val waterKg: List<Value> = emptyList(),
        val bmrKcal: List<Value> = emptyList(),
    )

    /** New readings for [weights], oldest first; anything already in [existing] (or repeated) is left out. */
    fun plan(weights: List<Weight>, extras: Extras, existing: List<Reading>, owner: Person?): List<Reading> {
        val kept = existing.toMutableList()
        val out = mutableListOf<Reading>()
        for (w in weights.sortedBy { it.timeMillis }) {
            val id = "hc-${w.id}"
            if (kept.any { it.id == id || (abs(it.timeMillis - w.timeMillis) <= SAME_MS && abs(it.weightKg - w.kg) <= SAME_KG) }) continue
            val r = Reading(id, w.timeMillis, w.zoneOffsetSeconds, owner?.id, w.kg, null, composition(w, extras, owner), HcStatus.IMPORTED)
            out += r; kept += r
        }
        return out
    }

    private fun composition(w: Weight, x: Extras, owner: Person?): Composition {
        fun near(values: List<Value>) = values.filter { abs(it.timeMillis - w.timeMillis) <= ATTACH_MS }
            .minByOrNull { abs(it.timeMillis - w.timeMillis) }?.value
        val fat = near(x.bodyFatPct)
        val bone = near(x.boneKg)
        val water = near(x.waterKg)
        val bmi = BodyComposition.compute(w.kg, null, owner?.heightCm, null, null).bmi
        return Composition(
            bmi = bmi,
            bodyFatPct = fat,
            leanMassKg = if (fat != null && bone != null) w.kg * (1 - fat / 100) - bone else null,
            boneMassKg = bone,
            bodyWaterPct = water?.let { it / w.kg * 100 },
            visceralFat = null,
            bmrKcal = near(x.bmrKcal),
        )
    }
}
