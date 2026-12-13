package dev.karasawaumi.dontforget.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import dev.karasawaumi.dontforget.logic.DEFAULT_TRIP_KEYWORDS
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChecklistItemEntity::class, SettingsEntity::class, ContextSettingEntity::class, ContextEntity::class,
        ReminderRecordEntity::class,
        EventRecordEntity::class,
        PlaceEntity::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun checklistItemDao(): ChecklistItemDao

    abstract fun placeDao(): PlaceDao

    abstract fun eventRecordDao(): EventRecordDao

    abstract fun reminderRecordDao(): ReminderRecordDao

    abstract fun contextDao(): ContextDao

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

        /** 第 3 版增加了情境表。八个内置情境在应用启动时写入。 */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `context` (" +
                        "`contextId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`contextId`))",
                )
            }
        }

        /** 第 4 版增加了提醒记录表。 */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminder_record` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`contextId` TEXT NOT NULL, " +
                        "`contextTitle` TEXT NOT NULL, " +
                        "`reason` TEXT NOT NULL, " +
                        "`triggeredAt` INTEGER NOT NULL, " +
                        "`handledAt` INTEGER, " +
                        "`handling` TEXT)",
                )
            }
        }

        /** 第 5 版增加了记录表。 */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `event_record` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`at` INTEGER NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`contextId` TEXT NOT NULL, " +
                        "`contextTitle` TEXT NOT NULL, " +
                        "`result` TEXT NOT NULL, " +
                        "`reason` TEXT NOT NULL, " +
                        "`mark` TEXT)",
                )
            }
        }

        /** 第 6 版增加了地点表。 */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `place` (" +
                        "`placeId` TEXT NOT NULL, " +
                        "`lat` REAL, " +
                        "`lon` REAL, " +
                        "`radiusMeters` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`placeId`))",
                )
            }
        }

        /** 第 7 版给地点增加了 WiFi 名称。 */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `place` ADD COLUMN `wifiSsid` TEXT")
            }
        }

        /** 第 8 版增加了行程关键词，以及提醒记录里合并进来的情境。 */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `tripKeywords` TEXT NOT NULL DEFAULT '$DEFAULT_TRIP_KEYWORDS'")
                db.execSQL("ALTER TABLE `reminder_record` ADD COLUMN `mergedContextIds` TEXT")
            }
        }

        /** 第 9 版给清单项增加了“未完成事项”和“已处理”两个标记。 */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `checklist_item` ADD COLUMN `unfinished` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `checklist_item` ADD COLUMN `resolved` INTEGER NOT NULL DEFAULT 0")
                // 下班清单里原来固定的一项“未完成事项”改由标记的事项生成（规格文档第 6.5 节），删掉固定的一项。
                db.execSQL("DELETE FROM `checklist_item` WHERE contextId = 'leave_office' AND title = '未完成事项'")
            }
        }

        /**
         * 第 10 版增加了静默运行。静默运行只对新安装默认开启：升级上来的安装保持原来的提醒，开关为关闭。
         * 还没有设置行时补一行默认值，否则会按新安装的默认值处理。开始时刻为 0。
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `quietRun` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `quietRunStartAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "INSERT INTO `settings` (" +
                        "`id`, `wakeEarliestMinutes`, `leaveOfficeFallbackMinutes`, `leaveHomeFallbackEnabled`, " +
                        "`leaveHomeFallbackMinutes`, `bedtimePrepMinutes`, `sleepDeadlineMinutes`, `lunchStartMinutes`, " +
                        "`lunchEndMinutes`, `homeArrivalWaitMinutes`, `locationDebounceMinutes`, `wifiDebounceSeconds`, " +
                        "`stillnessDebounceMinutes`, `delayedDelivery`, `quietRun`, `quietRunStartAt`, `tripKeywords`) " +
                        "SELECT 1, 360, 1140, 0, 480, 1350, 1410, 720, 840, 10, 2, 30, 5, 1, 0, 0, '$DEFAULT_TRIP_KEYWORDS' " +
                        "WHERE NOT EXISTS (SELECT 1 FROM `settings`)",
                )
            }
        }
    }
}
