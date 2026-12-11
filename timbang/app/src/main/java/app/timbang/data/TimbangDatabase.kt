package app.timbang.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Versions: 1 = app 0.1.0 (and 0.1.1, which added musclePct without bumping the version),
 * 2 = musclePct, 3 = no weight range (people are matched on their latest weigh-in).
 */
@Database(entities = [ReadingEntity::class, PersonEntity::class], version = 3, exportSchema = true)
abstract class TimbangDatabase : RoomDatabase() {
    abstract fun dao(): TimbangDao

    companion object {
        const val NAME = "timbang.db"

        fun open(context: Context, name: String = NAME): TimbangDatabase =
            Room.databaseBuilder(context, TimbangDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()

        /** 0.1.0 has no musclePct column and stored lean as weight − fat; 0.1.1 already has both changes. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val hasMuscle = db.query("PRAGMA table_info(`readings`)").use { c ->
                    val col = c.getColumnIndexOrThrow("name")
                    generateSequence { if (c.moveToNext()) c.getString(col) else null }.any { it == "musclePct" }
                }
                if (hasMuscle) return
                db.execSQL("ALTER TABLE `readings` ADD COLUMN `musclePct` REAL")
                db.execSQL(
                    "UPDATE `readings` SET `leanMassKg` = `leanMassKg` - `boneMassKg` " +
                        "WHERE `leanMassKg` IS NOT NULL AND `boneMassKg` IS NOT NULL",
                )
            }
        }

        /** minKg and maxKg are dropped; SQLite needs the table rebuilt for that. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `people_new` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `sex` TEXT, `birthDate` TEXT, " +
                        "`heightCm` REAL, `sendsToHealthConnect` INTEGER NOT NULL, " +
                        "`goalStartDate` TEXT, `goalStartKg` REAL, `goalKg` REAL, `goalDate` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "INSERT INTO `people_new` SELECT `id`, `name`, `sex`, `birthDate`, `heightCm`, `sendsToHealthConnect`, " +
                        "`goalStartDate`, `goalStartKg`, `goalKg`, `goalDate` FROM `people`",
                )
                db.execSQL("DROP TABLE `people`")
                db.execSQL("ALTER TABLE `people_new` RENAME TO `people`")
            }
        }
    }
}
