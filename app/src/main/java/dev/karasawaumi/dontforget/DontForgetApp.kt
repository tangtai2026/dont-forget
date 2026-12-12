package dev.karasawaumi.dontforget

import android.app.Application
import androidx.room.Room
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.ChecklistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DontForgetApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var checklistRepository: ChecklistRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = Room.databaseBuilder(this, AppDatabase::class.java, "dont-forget.db")
            .build()
        checklistRepository = ChecklistRepository(database, appScope)
        checklistRepository.initialize()
    }
}
