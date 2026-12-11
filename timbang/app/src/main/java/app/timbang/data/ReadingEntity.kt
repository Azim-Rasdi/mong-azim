package app.timbang.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import app.timbang.core.Composition
import app.timbang.core.HcStatus
import app.timbang.core.Reading

@Entity(tableName = "readings")
data class ReadingEntity(
    @PrimaryKey val id: String,
    val timeMillis: Long,
    val zoneOffsetSeconds: Int,
    val personId: String?,
    val weightKg: Double,
    val impedance: Int?,
    val bmi: Double?,
    val bodyFatPct: Double?,
    val leanMassKg: Double?,
    val boneMassKg: Double?,
    val bodyWaterPct: Double?,
    val visceralFat: Double?,
    val bmrKcal: Double?,
    val musclePct: Double?,
    val hcStatus: String,
) {
    fun toReading() = Reading(
        id, timeMillis, zoneOffsetSeconds, personId, weightKg, impedance,
        Composition(bmi, bodyFatPct, leanMassKg, boneMassKg, bodyWaterPct, visceralFat, bmrKcal, musclePct),
        HcStatus.valueOf(hcStatus),
    )

    companion object {
        fun from(r: Reading) = with(r.composition) {
            ReadingEntity(
                r.id, r.timeMillis, r.zoneOffsetSeconds, r.personId, r.weightKg, r.impedance,
                bmi, bodyFatPct, leanMassKg, boneMassKg, bodyWaterPct, visceralFat, bmrKcal, musclePct, r.hcStatus.name,
            )
        }
    }
}
