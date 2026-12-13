package dev.karasawaumi.dontforget

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.Handling
import dev.karasawaumi.dontforget.data.ReminderRecordEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 在设备上检查数据库：当前版本的结构与导出的一致，应用使用的数据库能正常读写。 */
@RunWith(AndroidJUnit4::class)
class DatabaseTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    /** 按导出的第 10 版结构建一个数据库，说明导出的结构与代码里的实体一致。 */
    @Test
    fun currentSchemaMatchesExportedSchema() {
        helper.createDatabase(TEST_DB, 10).close()
    }

    /** 应用使用的建库方式（带全部升级脚本）：写入一条提醒并处理后能读回来。 */
    @Test
    fun databaseOpenedWithMigrationsCanReadAndWrite() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(TEST_DB)
        val database = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .addMigrations(AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7)
            .addMigrations(AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10)
            .build()
        try {
            val dao = database.reminderRecordDao()
            val id = dao.insert(
                ReminderRecordEntity(contextId = "wake", contextTitle = "起床", reason = "测试", triggeredAt = 1L),
            )
            // 还没有处理时，它是这一情境最近一轮没有处理的提醒。
            assertEquals(id, dao.latestUnhandled(listOf("wake"))?.id)
            dao.handle(id, Handling.SKIP, 2L)
            // 处理之后不再是未处理的提醒，提醒记录里能读到处理方式。
            assertNull(dao.latestUnhandled(listOf("wake")))
            assertEquals(Handling.SKIP, dao.observeAll().first().single().handling)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val TEST_DB = "test.db"
    }
}
