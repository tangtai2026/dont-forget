package dev.karasawaumi.dontforget.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ChecklistItemEntity::class, SettingsEntity::class, ContextSettingEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun checklistItemDao(): ChecklistItemDao

    abstract fun settingsDao(): SettingsDao

    companion object {
        /** 第 2 版增加了设置表和情境设置表。 */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `settings` (" +
                        "`id` INTEGER NOT NULL, " +
                        "`wakeEarliestMinutes` INTEGER NOT NULL, " +
                        "`leaveOfficeFallbackMinutes` INTEGER NOT NULL, " +
                        "`leaveHomeFallbackEnabled` INTEGER NOT NULL, " +
                        "`leaveHomeFallbackMinutes` INTEGER NOT NULL, " +
                        "`bedtimePrepMinutes` INTEGER NOT NULL, " +
                        "`sleepDeadlineMinutes` INTEGER NOT NULL, " +
                        "`lunchStartMinutes` INTEGER NOT NULL, " +
                        "`lunchEndMinutes` INTEGER NOT NULL, " +
                        "`homeArrivalWaitMinutes` INTEGER NOT NULL, " +
                        "`locationDebounceMinutes` INTEGER NOT NULL, " +
                        "`wifiDebounceSeconds` INTEGER NOT NULL, " +
                        "`stillnessDebounceMinutes` INTEGER NOT NULL, " +
                        "`delayedDelivery` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `context_setting` (" +
                        "`contextId` TEXT NOT NULL, " +
                        "`weekDays` INTEGER NOT NULL, " +
                        "`enabled` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`contextId`))",
                )
            }
        }
    }
}
