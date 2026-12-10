package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MemoryEntity::class,
        CommandHistoryEntity::class,
        ProjectEntity::class,
        ReminderEntity::class,
        ActivityLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JaniDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao
    abstract fun commandHistoryDao(): CommandHistoryDao
    abstract fun projectDao(): ProjectDao
    abstract fun reminderDao(): ReminderDao
    abstract fun activityLogDao(): ActivityLogDao

    companion object {
        @Volatile
        private var INSTANCE: JaniDatabase? = null

        fun getInstance(context: Context): JaniDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JaniDatabase::class.java,
                    "jani_core_memory.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
