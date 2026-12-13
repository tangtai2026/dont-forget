package dev.karasawaumi.dontforget.logic

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.data.SettingsEntity
import kotlinx.coroutines.launch

private const val EXTRA_TRIGGER = "trigger"

/** 在设定的时间点安排闹钟。设置变化后调用 scheduleAll 重新安排。 */
class TimeAlarmScheduler(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)

    /** 是否允许使用精确闹钟。拿不到时改用不精确的闹钟，提醒会稍晚一些，但仍然会发出。 */
    fun canScheduleExact(): Boolean = canScheduleExact(manager)

    /** 设置变化时重新安排全部时间点。 */
    fun scheduleAll(settings: SettingsEntity) {
        val now = System.currentTimeMillis()
        TimeTrigger.entries.forEach { trigger ->
            val pending = PendingIntent.getBroadcast(
                context,
                trigger.ordinal,
                Intent(context, TimeAlarmReceiver::class.java).putExtra(EXTRA_TRIGGER, trigger.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (trigger == TimeTrigger.LEAVE_HOME_FALLBACK && !settings.leaveHomeFallbackEnabled) {
                manager.cancel(pending)
                return@forEach
            }
            // 有身体活动权限时按熄屏和静置判断睡前，不需要在固定时间提醒。
            if (trigger == TimeTrigger.BEDTIME_FALLBACK && hasActivityRecognitionPermission(context)) {
                manager.cancel(pending)
                return@forEach
            }
            // 今天的时间已经过去，或者离现在不到一分钟，就安排到明天。
            var at = atToday(trigger.minutesOf(settings))
            if (at < now + 60_000) at += DAY_MILLIS
            if (canScheduleExact()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }
        // 检查日历里的行程事件（规格文档第 3.4 节）。间隔短于 15 分钟的重复闹钟会被系统改成一小时，所以取 15 分钟。
        val tripCheck = PendingIntent.getBroadcast(
            context,
            100,
            Intent(context, TripCheckReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.setInexactRepeating(AlarmManager.RTC_WAKEUP, now + TRIP_CHECK_INTERVAL_MS, TRIP_CHECK_INTERVAL_MS, tripCheck)
    }

    private companion object {
        val DAY_MILLIS = 24 * 60 * 60 * 1000L
        val TRIP_CHECK_INTERVAL_MS = 15 * 60 * 1000L
    }
}

/** 是否允许使用精确闹钟。 */
internal fun canScheduleExact(manager: AlarmManager): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()

/** 到达设定时间时做出判断。 */
class TimeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(EXTRA_TRIGGER)
        val trigger = TimeTrigger.entries.firstOrNull { it.name == name } ?: return
        // 用户后来授予了身体活动权限，残留的闹钟不再提醒。
        if (trigger == TimeTrigger.BEDTIME_FALLBACK && hasActivityRecognitionPermission(context)) return
        val pending = goAsync()
        (context.applicationContext as DontForgetApp).triggerHandler.onTimeReached(trigger) { pending.finish() }
    }
}

/** 手机重启后恢复闹钟。恢复后不为错过的情境补发提醒。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as DontForgetApp
        val pending = goAsync()
        app.appScope.launch {
            app.alarmScheduler.scheduleAll(app.settingsRepository.currentSettings())
            pending.finish()
        }
        // 重启后地理围栏消失，由监听服务重新注册。系统不允许从后台启动前台服务时这次会失败，下次打开应用时会再启动。
        SignalService.start(context)
    }
}
