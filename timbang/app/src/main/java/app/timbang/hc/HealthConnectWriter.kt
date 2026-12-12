package app.timbang.hc

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import androidx.health.connect.client.units.Power
import app.timbang.core.HcImport
import app.timbang.core.HcStatus
import app.timbang.core.Reading
import app.timbang.data.Repository
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

private val scale = Device(type = Device.TYPE_SCALE, manufacturer = "Xiaomi", model = "Mi Body Composition Scale 2")

/** Record types Timbang writes, with the suffix of their client record id. */
private val types: List<Pair<KClass<out Record>, String>> = listOf(
    WeightRecord::class to "weight",
    BodyFatRecord::class to "body_fat",
    LeanBodyMassRecord::class to "lean_mass",
    BoneMassRecord::class to "bone_mass",
    BasalMetabolicRateRecord::class to "bmr",
    BodyWaterMassRecord::class to "body_water",
)

/** Every client record id a reading can have, in [recordsFor] order. */
fun clientRecordIds(readingId: String): List<String> = types.map { (_, suffix) -> "timbang-$readingId-$suffix" }

/** Health Connect records for one reading: weight always, the rest when the composition has them. */
fun recordsFor(r: Reading): List<Record> {
    val time = Instant.ofEpochMilli(r.timeMillis)
    val offset = ZoneOffset.ofTotalSeconds(r.zoneOffsetSeconds)
    fun meta(suffix: String) = Metadata.autoRecorded(scale, "timbang-${r.id}-$suffix", 1L)
    val c = r.composition
    return buildList {
        add(WeightRecord(time, offset, Mass.kilograms(r.weightKg), meta("weight")))
        c.bodyFatPct?.let { add(BodyFatRecord(time, offset, Percentage(it), meta("body_fat"))) }
        // Health Connect defines lean body mass as everything but fat, so bone stays in here.
        c.bodyFatPct?.let { add(LeanBodyMassRecord(time, offset, Mass.kilograms(r.weightKg * (1 - it / 100)), meta("lean_mass"))) }
        c.boneMassKg?.let { add(BoneMassRecord(time, offset, Mass.kilograms(it), meta("bone_mass"))) }
        c.bmrKcal?.let { add(BasalMetabolicRateRecord(time, offset, Power.kilocaloriesPerDay(it), meta("bmr"))) }
        c.bodyWaterPct?.let { add(BodyWaterMassRecord(time, offset, Mass.kilograms(it / 100 * r.weightKg), meta("body_water"))) }
    }
}

/** Records Timbang reads for an import: weights and the body composition other apps wrote with them. */
private val importTypes: List<KClass<out Record>> = listOf(
    WeightRecord::class, BodyFatRecord::class, BoneMassRecord::class, BodyWaterMassRecord::class, BasalMetabolicRateRecord::class,
)

private fun Record.isTimbangs(ownPackage: String) =
    metadata.clientRecordId?.startsWith("timbang-") == true || metadata.dataOrigin.packageName == ownPackage

/** Maps what Health Connect holds to [HcImport] input, leaving out anything Timbang wrote itself. */
fun importInput(
    weights: List<WeightRecord>,
    bodyFat: List<BodyFatRecord>,
    bone: List<BoneMassRecord>,
    water: List<BodyWaterMassRecord>,
    bmr: List<BasalMetabolicRateRecord>,
    ownPackage: String = "app.timbang",
    defaultOffset: (Instant) -> ZoneOffset = { ZoneId.systemDefault().rules.getOffset(it) },
): Pair<List<HcImport.Weight>, HcImport.Extras> {
    fun <T : Record> List<T>.others() = filterNot { it.isTimbangs(ownPackage) }
    val w = weights.others().map {
        val kg = it.weight.inKilograms
        HcImport.Weight(
            it.metadata.id.ifBlank { "${it.time.toEpochMilli()}-$kg" }, it.time.toEpochMilli(),
            (it.zoneOffset ?: defaultOffset(it.time)).totalSeconds, kg,
        )
    }
    val extras = HcImport.Extras(
        bodyFatPct = bodyFat.others().map { HcImport.Value(it.time.toEpochMilli(), it.percentage.value) },
        boneKg = bone.others().map { HcImport.Value(it.time.toEpochMilli(), it.mass.inKilograms) },
        waterKg = water.others().map { HcImport.Value(it.time.toEpochMilli(), it.mass.inKilograms) },
        bmrKcal = bmr.others().map { HcImport.Value(it.time.toEpochMilli(), it.basalMetabolicRate.inKilocaloriesPerDay) },
    )
    return w to extras
}

/** Writes the owner's readings to Health Connect; family readings never reach here (status NOT_SENT). */
class HealthConnectWriter(private val context: Context, private val repo: Repository) {

    val permissions: Set<String> = types.map { (type, _) -> HealthPermission.getWritePermission(type) }.toSet()

    /** Read access for importing, plus history so records older than 30 days are included. */
    val readPermissions: Set<String> =
        importTypes.map { HealthPermission.getReadPermission(it) }.toSet() + HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

    fun isAvailable(): Boolean = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private fun client(): HealthConnectClient? = if (isAvailable()) HealthConnectClient.getOrCreate(context) else null

    suspend fun hasPermissions(): Boolean =
        client()?.permissionController?.getGrantedPermissions()?.containsAll(permissions) == true

    /** Writes every pending or previously failed reading; a failure is marked FAILED and retried next time. */
    suspend fun syncPending() {
        val c = client() ?: return
        if (!hasPermissions()) return
        for (r in repo.pendingHc()) {
            try {
                c.insertRecords(recordsFor(r))
                repo.setHcStatus(r.id, HcStatus.WRITTEN)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                repo.setHcStatus(r.id, HcStatus.FAILED)
            }
        }
    }

    /** Imports weigh-ins other apps wrote to Health Connect; returns how many were new, or null without access. */
    suspend fun importFromOtherApps(): Int? {
        val c = client() ?: return null
        val granted = c.permissionController.getGrantedPermissions()
        if (!granted.contains(HealthPermission.getReadPermission(WeightRecord::class))) return null
        suspend fun <T : Record> all(type: KClass<T>): List<T> {
            if (!granted.contains(HealthPermission.getReadPermission(type))) return emptyList()
            val out = mutableListOf<T>()
            var token: String? = null
            do {
                val page = c.readRecords(ReadRecordsRequest(type, TimeRangeFilter.before(Instant.now().plusSeconds(60)), pageSize = 1000, pageToken = token))
                out += page.records
                token = page.pageToken
            } while (token != null)
            return out
        }
        val (weights, extras) = importInput(
            all(WeightRecord::class), all(BodyFatRecord::class), all(BoneMassRecord::class),
            all(BodyWaterMassRecord::class), all(BasalMetabolicRateRecord::class), context.packageName,
        )
        return repo.importFromHealthConnect(weights, extras)
    }

    /** Removes a reading's records from Health Connect (deleted or moved to someone else). */
    suspend fun deleteFor(readingId: String) {
        val c = client() ?: return
        types.zip(clientRecordIds(readingId)).forEach { (type, id) ->
            c.deleteRecords(type.first, recordIdsList = emptyList(), clientRecordIdsList = listOf(id))
        }
    }
}
