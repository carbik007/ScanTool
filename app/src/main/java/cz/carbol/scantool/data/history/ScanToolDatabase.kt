package cz.carbol.scantool.data.history

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ScanHistoryEntity::class], version = 1, exportSchema = false)
abstract class ScanToolDatabase : RoomDatabase() {
    abstract fun historyDao(): ScanHistoryDao

    companion object {
        @Volatile private var instance: ScanToolDatabase? = null

        fun get(context: Context): ScanToolDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                ScanToolDatabase::class.java,
                "scantool.db",
            ).build().also { instance = it }
        }
    }
}
