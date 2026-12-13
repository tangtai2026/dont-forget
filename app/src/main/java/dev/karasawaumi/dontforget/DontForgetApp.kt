package dev.karasawaumi.dontforget

import android.app.Application
import androidx.room.Room
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.CalendarRepository
import dev.karasawaumi.dontforget.data.ChecklistRepository
import dev.karasawaumi.dontforget.data.PlaceRepository
import dev.karasawaumi.dontforget.data.SettingsRepository
import dev.karasawaumi.dontforget.delivery.AppNotifications
import dev.karasawaumi.dontforget.delivery.ReminderRepository
import dev.karasawaumi.dontforget.logic.BedtimeSignals
import dev.karasawaumi.dontforget.logic.PlaceMonitor
import dev.karasawaumi.dontforget.logic.SignalService
import dev.karasawaumi.dontforget.logic.TripChecker
import dev.karasawaumi.dontforget.logic.TimeAlarmScheduler
import dev.karasawaumi.dontforget.logic.TriggerHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DontForgetApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var checklistRepository: ChecklistRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var reminderRepository: ReminderRepository
        private set

    lateinit var database: AppDatabase
        private set

    lateinit var alarmScheduler: TimeAlarmScheduler
        private set

    lateinit var triggerHandler: TriggerHandler
        private set

    lateinit var placeRepository: PlaceRepository

    lateinit var placeMonitor: PlaceMonitor
        private set

    lateinit var calendarRepository: CalendarRepository
        private set

    lateinit var tripChecker: TripChecker
        private set

    lateinit var bedtimeSignals: BedtimeSignals
        private set

    /** 身体活动权限变化后，睡前的提醒方式随之变化，重新安排闹钟。 */
    fun onStillnessAvailabilityChanged() {
        appScope.launch { alarmScheduler.scheduleAll(settingsRepository.currentSettings()) }
    }

    override fun onCreate() {
        super.onCreate()
        AppNotifications.createChannels(this)
        database = Room.databaseBuilder(this, AppDatabase::class.java, "dont-forget.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .addMigrations(AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7)
            .addMigrations(AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9)
            .addMigrations(AppDatabase.MIGRATION_9_10)
            .build()
        reminderRepository = ReminderRepository(database, this, appScope)
        alarmScheduler = TimeAlarmScheduler(this)
        triggerHandler = TriggerHandler(database, reminderRepository, appScope)
        bedtimeSignals = BedtimeSignals(this, database, triggerHandler, appScope)
        checklistRepository = ChecklistRepository(database, appScope)
        checklistRepository.initialize()
        settingsRepository = SettingsRepository(database, appScope)
        settingsRepository.initialize()
        calendarRepository = CalendarRepository(this)
        placeRepository = PlaceRepository(database, this, appScope)
        placeRepository.initialize()
        placeMonitor = PlaceMonitor(this, database, placeRepository, settingsRepository, reminderRepository, appScope)
        // 应用启动时检查一次日历，之后由固定间隔的检查接上。
        tripChecker = TripChecker(this, database, calendarRepository, reminderRepository, appScope)
        tripChecker.check()
        // 应用启动和设置变化时重新安排闹钟，所以手机重启后闹钟也能恢复。
        appScope.launch {
            settingsRepository.observeSettings().collect { alarmScheduler.scheduleAll(it) }
        }
        // 监听解锁需要进程一直运行。
        SignalService.start(this)
    }
}
