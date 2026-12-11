package app.timbang.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import app.timbang.core.Goal
import app.timbang.core.Person
import app.timbang.core.Sex
import java.time.LocalDate

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sex: String?,
    val birthDate: String?,
    val heightCm: Double?,
    val minKg: Double?,
    val maxKg: Double?,
    val sendsToHealthConnect: Boolean,
    val goalStartDate: String?,
    val goalStartKg: Double?,
    val goalKg: Double?,
    val goalDate: String?,
) {
    fun toPerson(): Person {
        val goal = if (goalStartDate != null && goalStartKg != null && goalKg != null && goalDate != null) {
            Goal(LocalDate.parse(goalStartDate), goalStartKg, goalKg, LocalDate.parse(goalDate))
        } else null
        return Person(
            id, name, sex?.let(Sex::valueOf), birthDate?.let(LocalDate::parse), heightCm,
            minKg, maxKg, sendsToHealthConnect, goal,
        )
    }

    companion object {
        fun from(p: Person) = PersonEntity(
            p.id, p.name, p.sex?.name, p.birthDate?.toString(), p.heightCm, p.minKg, p.maxKg, p.sendsToHealthConnect,
            p.goal?.startDate?.toString(), p.goal?.startKg, p.goal?.goalKg, p.goal?.goalDate?.toString(),
        )
    }
}
