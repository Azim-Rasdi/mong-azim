package app.timbang.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Everything the app keeps, as written to timbang-backup.json. */
data class Backup(
    val app: String = APP,
    val version: Int = VERSION,
    val backupTime: String,
    val scaleAddress: String?,
    val people: List<Person>,
    val readings: List<Reading>,
) {
    companion object {
        const val APP = "Timbang"
        const val VERSION = 1
    }
}

object BackupCodec {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(b: Backup): String = json.encodeToString(BackupDto.serializer(), b.toDto())

    /** Fails, without throwing, on a file that isn't a Timbang backup this version can read. */
    fun decode(text: String): Result<Backup> = runCatching {
        val dto = json.decodeFromString(BackupDto.serializer(), text)
        require(dto.app == Backup.APP) { "Not a Timbang backup" }
        require(dto.version <= Backup.VERSION) { "Backup is from a newer Timbang (version ${dto.version})" }
        dto.toBackup()
    }

    /** [existing] plus the [incoming] readings whose id isn't already there, oldest first. */
    fun merge(existing: List<Reading>, incoming: List<Reading>): List<Reading> {
        val ids = existing.mapTo(HashSet()) { it.id }
        return (existing + incoming.filter { it.id !in ids }.distinctBy { it.id }).sortedBy { it.timeMillis }
    }

    private fun Backup.toDto() = BackupDto(
        app, version, backupTime, ScaleDto(scaleAddress),
        people.map { it.toDto() }, readings.sortedBy { it.timeMillis }.map { it.toDto() },
    )

    private fun BackupDto.toBackup() = Backup(
        app, version, backupTime ?: "", scale?.address, people.map { it.toPerson() }, readings.map { it.toReading() },
    )

    private fun Person.toDto() = PersonDto(
        id, name, sex?.name?.lowercase(), birthDate?.toString(), heightCm, listOfNotNull(minKg, maxKg).takeIf { it.size == 2 } ?: emptyList(), sendsToHealthConnect,
        goal?.let { GoalDto(it.startDate.toString(), it.startKg, it.goalKg, it.goalDate.toString()) },
    )

    private fun PersonDto.toPerson(): Person {
        require(weightRangeKg.size == 2 || weightRangeKg.isEmpty()) { "weight_range_kg needs two numbers, or none" }
        return Person(
            id, name, sex?.let { Sex.valueOf(it.uppercase()) }, birthDate?.let(LocalDate::parse), heightCm,
            weightRangeKg.getOrNull(0), weightRangeKg.getOrNull(1), healthConnect,
            goal?.let { Goal(LocalDate.parse(it.startDate), it.startKg, it.goalKg, LocalDate.parse(it.goalDate)) },
        )
    }

    private fun Reading.toDto(): ReadingDto {
        val c = composition
        val time = OffsetDateTime.ofInstant(Instant.ofEpochMilli(timeMillis), ZoneOffset.ofTotalSeconds(zoneOffsetSeconds))
        return ReadingDto(
            id, time.toString(), personId, weightKg, impedance,
            c.bmi, c.bodyFatPct, c.leanMassKg, c.boneMassKg, c.bodyWaterPct, c.visceralFat, c.bmrKcal,
            c.musclePct, hcStatus.name.lowercase(),
        )
    }

    private fun ReadingDto.toReading(): Reading {
        val t = OffsetDateTime.parse(time)
        return Reading(
            id, t.toInstant().toEpochMilli(), t.offset.totalSeconds, person, weightKg, impedanceOhm,
            Composition(bmi, bodyFatPct, leanMassKg, boneMassKg, bodyWaterPct, visceralFat, bmrKcal, musclePct),
            HcStatus.valueOf(healthConnect.uppercase()),
        )
    }
}

@Serializable
private data class BackupDto(
    val app: String,
    val version: Int = 1,
    @SerialName("backup_time") val backupTime: String? = null,
    val scale: ScaleDto? = null,
    val people: List<PersonDto> = emptyList(),
    val readings: List<ReadingDto> = emptyList(),
)

@Serializable
private data class ScaleDto(val address: String?)

@Serializable
private data class PersonDto(
    val id: String,
    val name: String,
    val sex: String? = null,
    @SerialName("birth_date") val birthDate: String? = null,
    @SerialName("height_cm") val heightCm: Double? = null,
    @SerialName("weight_range_kg") val weightRangeKg: List<Double> = emptyList(),
    @SerialName("health_connect") val healthConnect: Boolean = false,
    val goal: GoalDto? = null,
)

@Serializable
private data class GoalDto(
    @SerialName("start_date") val startDate: String,
    @SerialName("start_kg") val startKg: Double,
    @SerialName("goal_kg") val goalKg: Double,
    @SerialName("goal_date") val goalDate: String,
)

@Serializable
private data class ReadingDto(
    val id: String,
    val time: String,
    val person: String? = null,
    @SerialName("weight_kg") val weightKg: Double,
    @SerialName("impedance_ohm") val impedanceOhm: Int? = null,
    val bmi: Double? = null,
    @SerialName("body_fat_pct") val bodyFatPct: Double? = null,
    @SerialName("lean_mass_kg") val leanMassKg: Double? = null,
    @SerialName("bone_mass_kg") val boneMassKg: Double? = null,
    @SerialName("body_water_pct") val bodyWaterPct: Double? = null,
    @SerialName("visceral_fat") val visceralFat: Double? = null,
    @SerialName("bmr_kcal") val bmrKcal: Double? = null,
    @SerialName("muscle_pct") val musclePct: Double? = null,
    @SerialName("health_connect") val healthConnect: String = "not_sent",
)
