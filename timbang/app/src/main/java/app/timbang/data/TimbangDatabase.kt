package app.timbang.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ReadingEntity::class, PersonEntity::class], version = 1, exportSchema = true)
abstract class TimbangDatabase : RoomDatabase() {
    abstract fun dao(): TimbangDao

    companion object {
        const val NAME = "timbang.db"
        fun open(context: Context): TimbangDatabase =
            Room.databaseBuilder(context, TimbangDatabase::class.java, NAME).build()
    }
}
