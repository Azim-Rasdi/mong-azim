package app.timbang.data

import app.timbang.core.Backup
import app.timbang.core.BodyComposition
import app.timbang.core.HcStatus
import app.timbang.core.Person
import app.timbang.core.Reading
import app.timbang.core.WeighIn
import app.timbang.core.withRangeFrom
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
        person?.let { setRangeIfMissing(it.id, w.weightKg) }
        return r
    }

    /** Someone added without a weight range gets one from the first weigh-in that is theirs. */
    private suspend fun setRangeIfMissing(personId: String, weightKg: Double) {
        val p = dao.person(personId)?.toPerson() ?: return
        val ranged = p.withRangeFrom(weightKg)
        if (ranged != p) dao.upsertPerson(PersonEntity.from(ranged))
    }

    /** Moves a reading to another person (or nobody), recomputing what depends on who it is. */
    suspend fun assign(readingId: String, personId: String?) {
        val r = dao.reading(readingId)?.toReading() ?: return
        val person = personId?.let { dao.person(it)?.toPerson() }
        dao.upsertReading(ReadingEntity.from(forPerson(r, person)))
        person?.let { setRangeIfMissing(it.id, r.weightKg) }
    }

    suspend fun delete(readingId: String) = dao.deleteReading(readingId)

    suspend fun setHcStatus(readingId: String, s: HcStatus) = dao.setHcStatus(readingId, s.name)

    /** Readings still to be written to Health Connect (new or failed before). */
    suspend fun pendingHc(): List<Reading> = dao.pendingHc().map { it.toReading() }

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
    suspend fun restore(b: Backup) {
        dao.replacePeople(b.people.map(PersonEntity::from))
        dao.insertReadingsIfAbsent(b.readings.map(ReadingEntity::from))
        if (b.scaleAddress != null) settings.setScaleAddress(b.scaleAddress)
    }

    private fun forPerson(r: Reading, person: Person?): Reading {
        val localDate = Instant.ofEpochMilli(r.timeMillis).atZone(zone).toLocalDate()
        val composition = BodyComposition.compute(
            r.weightKg, r.impedance, person?.heightCm, person?.ageOn(localDate), person?.sex,
        )
        val status = when {
            person?.sendsToHealthConnect != true -> HcStatus.NOT_SENT
            r.hcStatus == HcStatus.WRITTEN && r.personId == person.id -> HcStatus.WRITTEN
            else -> HcStatus.PENDING
        }
        return r.copy(personId = person?.id, composition = composition, hcStatus = status)
    }
}
