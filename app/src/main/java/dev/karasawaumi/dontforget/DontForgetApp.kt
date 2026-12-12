package dev.karasawaumi.dontforget

import android.app.Application
import androidx.room.Room
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.ChecklistRepository
import dev.karasawaumi.dontforget.data.SettingsRepository
import dev.karasawaumi.dontforget.delivery.AppNotifications
import dev.karasawaumi.dontforget.delivery.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DontForgetApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var checklistRepository: ChecklistRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var reminderRepository: ReminderRepository
        private set

    override fun onCreate() {
        super.onCreate()
        AppNotifications.createChannels(this)
        val database = Room.databaseBuilder(this, AppDatabase::class.java, "dont-forget.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .build()
        reminderRepository = ReminderRepository(database, this, appScope)
        checklistRepository = ChecklistRepository(database, appScope)
        checklistRepository.initialize()
        settingsRepository = SettingsRepository(database, appScope)
        settingsRepository.initialize()
    }
}
