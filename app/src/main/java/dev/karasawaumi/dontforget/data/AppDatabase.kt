package dev.karasawaumi.dontforget.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [ChecklistItemEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun checklistItemDao(): ChecklistItemDao
}
