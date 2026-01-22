package com.nulltrack.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.nulltrack.data.database.dao.MedicationDao
import com.nulltrack.data.database.dao.MoodDao
import com.nulltrack.data.database.dao.SleepDao
import com.nulltrack.data.database.entity.*

@Database(
    entities = [
        MoodEntry::class,
        SleepSession::class,
        SleepRecording::class,
        Medication::class,
        MedLog::class
    ],
    version = 1,
    exportSchema = true
)
abstract class NullTrackDatabase : RoomDatabase() {
    abstract fun moodDao(): MoodDao
    abstract fun sleepDao(): SleepDao
    abstract fun medicationDao(): MedicationDao

    companion object {
        @Volatile
        private var INSTANCE: NullTrackDatabase? = null

        fun getDatabase(context: Context): NullTrackDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    NullTrackDatabase::class.java,
                    "nulltrack_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
