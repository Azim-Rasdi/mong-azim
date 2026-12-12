package app.timbang.data

import app.timbang.core.Backup
import app.timbang.core.BodyComposition
import app.timbang.core.Composition
import app.timbang.core.HcImport
import app.timbang.core.HcStatus
import app.timbang.core.Person
import app.timbang.core.Reading
import app.timbang.core.WeighIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

class Repository(
    db: TimbangDatabase,
    val settings: SettingsStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dao = db.dao()

    /** All readings, oldest first. */
    fun readings(): Flow<List<Reading>> = dao.readings().map { rows -> rows.map { it.toReading() } }

    fun people(): Flow<List<Person>> = dao.people().map { rows -> rows.map { it.toPerson() } }

    suspend fun saveWeighIn(w: WeighIn, person: Person?): Reading {
        val offset = zone.rules.getOffset(Instant.ofEpochMilli(w.receivedAtMillis)).totalSeconds
        val base = Reading(UUID.randomUUID().toString(), w.receivedAtMillis, offset, null, w.weightKg, w.impedance,
            BodyComposition.compute(w.weightKg, null, null, null, null), HcStatus.NOT_SENT)
        val r = forPerson(base, person)
        dao.upsertReading(ReadingEntity.from(r))
        return r
    }

    /** Moves a reading to another person (or nobody), recomputing what depends on who it is. */
    suspend fun assign(readingId: String, personId: String?) {
        val r = dao.reading(readingId)?.toReading() ?: return
        val person = personId?.let { dao.person(it)?.toPerson() }
        dao.upsertReading(ReadingEntity.from(forPerson(r, person)))
    }

    suspend fun delete(readingId: String) = dao.deleteReading(readingId)

    suspend fun setHcStatus(readingId: String, s: HcStatus) = dao.setHcStatus(readingId, s.name)

    /** Readings still to be written to Health Connect (new or failed before). */
    suspend fun pendingHc(): List<Reading> = dao.pendingHc().map { it.toReading() }

    /** Adds weigh-ins other apps wrote to Health Connect, for the owner; returns how many were new. */
    suspend fun importFromHealthConnect(weights: List<HcImport.Weight>, extras: HcImport.Extras): Int {
        val owner = dao.allPeople().map { it.toPerson() }.firstOrNull { it.sendsToHealthConnect }
        val new = HcImport.plan(weights, extras, dao.allReadings().map { it.toReading() }, owner)
        dao.insertReadingsIfAbsent(new.map(ReadingEntity::from))
        return new.size
    }

    suspend fun upsertPerson(p: Person) = dao.upsertPerson(PersonEntity.from(p))

    suspend fun snapshot(): Backup {
        val now = OffsetDateTime.ofInstant(Instant.ofEpochMilli(clock()), zone)
        return Backup(
            backupTime = now.toString(),
            scaleAddress = settings.scaleAddress.first(),
            people = dao.allPeople().map { it.toPerson() },
            readings = dao.allReadings().map { it.toReading() },
        )
    }

    /** People are replaced by the backup's; readings already here are kept and not duplicated. */
    /**
     * Restores a backup into whatever is on the phone: its people are added or updated (others stay), and only
     * readings not already here are added. Body composition is recalculated, so older files get today's formulas.
     */
    suspend fun restore(b: Backup) {
        b.people.forEach { upsertPerson(it) }
        val people = b.people.associateBy { it.id }
        val readings = b.readings.map { r -> r.copy(composition = compositionFor(r, r.personId?.let(people::get))) }
        dao.insertReadingsIfAbsent(readings.map(ReadingEntity::from))
        if (b.scaleAddress != null) settings.setScaleAddress(b.scaleAddress)
    }

    private fun compositionFor(r: Reading, person: Person?): Composition {
        val localDate = Instant.ofEpochMilli(r.timeMillis).atZone(zone).toLocalDate()
        val computed = BodyComposition.compute(r.weightKg, r.impedance, person?.heightCm, person?.ageOn(localDate), person?.sex)
        // Imported readings carry the other app's body composition: only the BMI depends on who it is.
        return if (r.hcStatus == HcStatus.IMPORTED) r.composition.copy(bmi = computed.bmi) else computed
    }

    private fun forPerson(r: Reading, person: Person?): Reading {
        val composition = compositionFor(r, person)
        val status = when {
            r.hcStatus == HcStatus.IMPORTED -> HcStatus.IMPORTED // already in Health Connect
            person?.sendsToHealthConnect != true -> HcStatus.NOT_SENT
            r.hcStatus == HcStatus.WRITTEN && r.personId == person.id -> HcStatus.WRITTEN
            else -> HcStatus.PENDING
        }
        return r.copy(personId = person?.id, composition = composition, hcStatus = status)
    }
}
