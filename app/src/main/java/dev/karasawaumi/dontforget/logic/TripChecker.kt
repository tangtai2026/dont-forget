package dev.karasawaumi.dontforget.logic

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.CalendarRepository
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.delivery.ReminderRepository
import dev.karasawaumi.dontforget.checklist.ContextIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 行程情境的自动触发：在日历里查找 24 小时内开始的行程事件，“出远门”因此提醒（规格文档第 3.4 节）。 */
class TripChecker(
    private val context: Context,
    private val database: AppDatabase,
    private val calendarRepository: CalendarRepository,
    private val reminderRepository: ReminderRepository,
    private val scope: CoroutineScope,
) {
    /** 检查一次日历并返回这次检查的任务。没有日历权限、情境关闭、没有需要提醒的行程时不做任何事。 */
    fun check() = scope.launch {
            if (!calendarRepository.hasPermission()) return@launch
            val settings = database.settingsDao().getSettings() ?: return@launch
            // 行程事件不一定在哪个星期，所以只看情境开关，不看适用星期。
            if (database.settingsDao().getContextSetting(ContextIds.TRIP)?.enabled == false) return@launch
            val now = System.currentTimeMillis()
            val keywords = parseKeywords(settings.tripKeywords)
            if (keywords.isEmpty()) return@launch
            val events = calendarRepository.eventsBetween(now, now + TRIP_LEAD_MS)
            val trips = tripEvents(events, keywords, now)
            if (trips.isEmpty()) return@launch

            // 同一条行程只提醒一次：提醒时写入的判断记录里写着同样的原因。
            val reminded = database.eventRecordDao().since(now - 2 * TRIP_LEAD_MS)
                .filter { it.kind == EventKind.JUDGMENT && it.contextId == ContextIds.TRIP }
                .map { it.reason }
                .toSet()
            val pending = trips.filter { tripReason(it) !in reminded }
            if (pending.isEmpty()) return@launch

            val title = database.contextDao().get(ContextIds.TRIP)?.title ?: ContextIds.TRIP
            // 有几条行程都到了提醒时间时，提醒最早开始的那一条。
            val reason = tripReason(pending.first())
            database.eventRecordDao().insert(
                EventRecordEntity(
                    at = now,
                    kind = EventKind.JUDGMENT,
                    contextId = ContextIds.TRIP,
                    contextTitle = title,
                    result = JudgmentRules.RESULT_REMINDED,
                    reason = reason,
                ),
            )
            reminderRepository.remind(ContextIds.TRIP, title, reason)
        }
}

/** 按固定间隔检查日历。手机休眠时检查会推迟到醒来之后。 */
class TripCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as DontForgetApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                app.tripChecker.check().join()
            } finally {
                pending.finish()
            }
        }
    }
}
