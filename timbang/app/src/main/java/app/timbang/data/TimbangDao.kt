package app.timbang.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TimbangDao {
    @Query("SELECT * FROM readings ORDER BY timeMillis")
    fun readings(): Flow<List<ReadingEntity>>

    @Query("SELECT * FROM readings ORDER BY timeMillis")
    suspend fun allReadings(): List<ReadingEntity>

    @Query("SELECT * FROM readings WHERE id = :id")
    suspend fun reading(id: String): ReadingEntity?

    @Query("SELECT * FROM readings WHERE hcStatus IN ('PENDING', 'FAILED') ORDER BY timeMillis")
    suspend fun pendingHc(): List<ReadingEntity>

    @Upsert
    suspend fun upsertReading(r: ReadingEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReadingsIfAbsent(rs: List<ReadingEntity>)

    @Query("UPDATE readings SET hcStatus = :status WHERE id = :id")
    suspend fun setHcStatus(id: String, status: String)

    @Query("DELETE FROM readings WHERE id = :id")
    suspend fun deleteReading(id: String)

    @Query("SELECT * FROM people ORDER BY name")
    fun people(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people ORDER BY name")
    suspend fun allPeople(): List<PersonEntity>

    @Query("SELECT * FROM people WHERE id = :id")
    suspend fun person(id: String): PersonEntity?

    @Upsert
    suspend fun upsertPersonRow(p: PersonEntity)

    @Query("UPDATE people SET sendsToHealthConnect = 0 WHERE id != :keepId")
    suspend fun clearHealthConnectExcept(keepId: String)

    @Query("DELETE FROM people")
    suspend fun deleteAllPeople()

    /** Only one person's readings go to Health Connect. */
    @Transaction
    suspend fun upsertPerson(p: PersonEntity) {
        if (p.sendsToHealthConnect) clearHealthConnectExcept(p.id)
        upsertPersonRow(p)
    }

    @Transaction
    suspend fun replacePeople(people: List<PersonEntity>) {
        deleteAllPeople()
        people.forEach { upsertPerson(it) }
    }
}
