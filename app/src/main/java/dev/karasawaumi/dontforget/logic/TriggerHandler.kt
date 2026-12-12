package dev.karasawaumi.dontforget.logic

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.ContextSettingEntity
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.data.SettingsEntity
import dev.karasawaumi.dontforget.data.appliesOn
import dev.karasawaumi.dontforget.delivery.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 信号到达时做出判断并记录。目前有到达设定时间和手机解锁两种信号，
 * 后续各票的信号（位置、熄屏等）也在这里增加处理。
 */
class TriggerHandler(
    private val database: AppDatabase,
    private val reminderRepository: ReminderRepository,
    private val scope: CoroutineScope,
) {
    /** 闹钟晚于设定时间这么久时，认为是错过的提醒，不再补发。 */
    private val lateLimitMs = 10 * 60 * 1000L

    /** 到达一个设定的时间点。写入的判断记录之后，onDone 才被调用。 */
    fun onTimeReached(trigger: TimeTrigger, onDone: () -> Unit = {}) {
        scope.launch {
            try {
                onTimeReached(trigger)
            } finally {
                onDone()
            }
        }
    }

    /** 手机解锁了。写入记录之后，onDone 才被调用。 */
    fun onUnlock(onDone: () -> Unit = {}) {
        scope.launch {
            try {
                handleUnlock()
            } finally {
                onDone()
            }
        }
    }

    private suspend fun handleUnlock() {
        val now = System.currentTimeMillis()
        val settings = database.settingsDao().getSettings() ?: SettingsEntity()
        val title = database.contextDao().get(ContextIds.WAKE)?.title ?: ContextIds.WAKE

        database.eventRecordDao().insert(
            EventRecordEntity(
                at = now,
                kind = EventKind.UNLOCK,
                contextId = ContextIds.WAKE,
                contextTitle = title,
                result = "收到信号",
                reason = "手机解锁",
            ),
        )

        val contextSetting = database.settingsDao().getContextSetting(ContextIds.WAKE)
            ?: ContextSettingEntity(ContextIds.WAKE, ContextSettingEntity.defaultWeekDays(ContextIds.WAKE))
        val decision = JudgmentRules.decideOnUnlock(
            now = now,
            dayStart = wakeDayStart(now, settings.wakeEarliestMinutes),
            enabled = contextSetting.enabled,
            appliesToday = contextSetting.appliesOn(todayIndex()),
            events = database.eventRecordDao().since(dayStart(now)),
        )
        if (decision is Decision.Remind) {
            database.eventRecordDao().insert(
                EventRecordEntity(
                    at = now,
                    kind = EventKind.JUDGMENT,
                    contextId = ContextIds.WAKE,
                    contextTitle = title,
                    result = JudgmentRules.RESULT_REMINDED,
                    reason = decision.reason,
                ),
            )
            reminderRepository.remind(ContextIds.WAKE, title, decision.reason)
        }
    }

    private suspend fun onTimeReached(trigger: TimeTrigger) {
        val settings = database.settingsDao().getSettings() ?: SettingsEntity()
        val now = System.currentTimeMillis()
        val title = database.contextDao().get(trigger.contextId)?.title ?: trigger.contextId

        suspend fun log(kind: EventKind, result: String, reason: String) {
            database.eventRecordDao().insert(
                EventRecordEntity(
                    at = now,
                    kind = kind,
                    contextId = trigger.contextId,
                    contextTitle = title,
                    result = result,
                    reason = reason,
                ),
            )
        }

        // 出门兜底关闭时不提醒，即使还有残留的闹钟。
        if (trigger == TimeTrigger.LEAVE_HOME_FALLBACK && !settings.leaveHomeFallbackEnabled) return

        // 规格文档第 3.3 节第 1 条：恢复后不为错过的情境补发提醒。
        val scheduledAt = atToday(trigger.minutesOf(settings))
        if (now - scheduledAt > lateLimitMs) {
            log(EventKind.TIME_REACHED, "不提醒", "闹钟在设定的时间之后才触发，错过的提醒不补发")
            return
        }

        val contextSetting = database.settingsDao().getContextSetting(trigger.contextId)
            ?: ContextSettingEntity(trigger.contextId, ContextSettingEntity.defaultWeekDays(trigger.contextId))
        val dayStart = dayStart(now)
        val decision = JudgmentRules.decideAtTime(
            trigger = trigger,
            now = now,
            dayStart = dayStart,
            enabled = contextSetting.enabled,
            appliesToday = contextSetting.appliesOn(todayIndex()),
            events = database.eventRecordDao().since(dayStart),
        )
        when (decision) {
            is Decision.Remind -> {
                log(EventKind.JUDGMENT, JudgmentRules.RESULT_REMINDED, decision.reason)
                reminderRepository.remind(trigger.contextId, title, decision.reason)
            }

            is Decision.Skip -> log(EventKind.TIME_REACHED, "不提醒", decision.reason)
        }
    }
}
