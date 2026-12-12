package dev.karasawaumi.dontforget

import android.app.Application
import androidx.room.Room
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.ChecklistRepository
import dev.karasawaumi.dontforget.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DontForgetApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var checklistRepository: ChecklistRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = Room.databaseBuilder(this, AppDatabase::class.java, "dont-forget.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()
        checklistRepository = ChecklistRepository(database, appScope)
        checklistRepository.initialize()
        settingsRepository = SettingsRepository(database, appScope)
        settingsRepository.initialize()
    }
}
