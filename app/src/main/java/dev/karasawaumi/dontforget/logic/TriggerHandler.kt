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
 * 信号到达时做出判断并记录。目前有到达设定时间、手机解锁、熄屏并静置三种信号，
 * 后续各票的信号（位置、WiFi 等）也在这里增加处理。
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

    /** 手机熄屏并静置达到了静置防抖时长，对睡前情境做出判断。 */
    fun onStillness(stillSince: Long, debounceMinutes: Int) {
        scope.launch { handleBedtime(stillSince, debounceMinutes) }
    }

    private suspend fun handleBedtime(stillSince: Long, debounceMinutes: Int) {
        val settings = database.settingsDao().getSettings() ?: SettingsEntity()
        val now = System.currentTimeMillis()
        val title = database.contextDao().get(ContextIds.BEDTIME)?.title ?: ContextIds.BEDTIME
        val nightStart = nightStart(stillSince, settings.bedtimePrepMinutes)
        val contextSetting = database.settingsDao().getContextSetting(ContextIds.BEDTIME)
            ?: ContextSettingEntity(ContextIds.BEDTIME, ContextSettingEntity.defaultWeekDays(ContextIds.BEDTIME))
        val decision = JudgmentRules.decideBedtime(
            now = now,
            nightStart = nightStart,
            deadline = sleepDeadline(nightStart, settings.sleepDeadlineMinutes),
            enabled = contextSetting.enabled,
            // 睡前可以跨过 0 点，适用星期按这一轮开始的那一天算。
            appliesTonight = contextSetting.appliesOn(dayIndexOf(nightStart)),
            events = database.eventRecordDao().since(nightStart),
            // 睡前情境要求在家（规格文档第 3.2 节的 T6）。位置无法确定时不因此拦住提醒。
            atHome = PlaceRules.isHomeForBedtime(database.eventRecordDao().lastPlaceState()?.result),
            remindReason = JudgmentRules.STILLNESS_REASON_PREFIX + "$debounceMinutes 分钟",
        )
        when (decision) {
            is Decision.Remind -> {
                database.eventRecordDao().insert(
                    EventRecordEntity(
                        at = now,
                        kind = EventKind.JUDGMENT,
                        contextId = ContextIds.BEDTIME,
                        contextTitle = title,
                        result = JudgmentRules.RESULT_REMINDED,
                        reason = decision.reason,
                    ),
                )
                reminderRepository.remind(ContextIds.BEDTIME, title, decision.reason)
            }

            is Decision.Skip -> database.eventRecordDao().insert(
                EventRecordEntity(
                    at = now,
                    kind = EventKind.STILLNESS,
                    contextId = ContextIds.BEDTIME,
                    contextTitle = title,
                    result = "不提醒",
                    reason = decision.reason,
                ),
            )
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
        // 出门兜底与离开家的提醒算同一轮：回到过家（状态重新变为“在家”）之后，兜底时间照常提醒。
        val homeSince = if (trigger == TimeTrigger.LEAVE_HOME_FALLBACK) {
            database.eventRecordDao().lastPlaceState()
                ?.takeIf { it.result == PlaceState.AT_HOME.label }
                ?.at
        } else {
            null
        }
        val roundStart = PlaceRules.leaveHomeRoundStart(dayStart, homeSince)
        val decision = if (trigger == TimeTrigger.BEDTIME_FALLBACK) {
            // 没有身体活动权限时的睡前提醒。这一轮从准备睡觉时间开始，睡前可以跨过 0 点，
            // 所以适用星期按这一轮开始的那一天算。
            val start = nightStart(now, settings.bedtimePrepMinutes)
            JudgmentRules.decideBedtime(
                now = now,
                nightStart = start,
                deadline = sleepDeadline(start, settings.sleepDeadlineMinutes),
                enabled = contextSetting.enabled,
                appliesTonight = contextSetting.appliesOn(dayIndexOf(start)),
                events = database.eventRecordDao().since(start),
                atHome = PlaceRules.isHomeForBedtime(database.eventRecordDao().lastPlaceState()?.result),
                remindReason = trigger.reason,
            )
        } else if (trigger == TimeTrigger.LEAVE_OFFICE_FALLBACK) {
            // 下班兜底：到时间时仍在公司才提醒；提醒之后当天真正离开公司时不再重复提醒（规格文档第 5.4 节）。
            PlaceRules.decideLeaveOfficeFallback(
                now = now,
                dayStart = dayStart,
                atOffice = database.eventRecordDao().lastPlaceState()?.result == PlaceState.AT_OFFICE.label,
                enabled = contextSetting.enabled,
                appliesToday = contextSetting.appliesOn(todayIndex()),
                events = database.eventRecordDao().since(dayStart),
                reason = trigger.reason,
            )
        } else {
            JudgmentRules.decideAtTime(
                trigger = trigger,
                now = now,
                dayStart = dayStart,
                enabled = contextSetting.enabled,
                appliesToday = contextSetting.appliesOn(todayIndex()),
                events = database.eventRecordDao().since(roundStart),
            )
        }
        when (decision) {
            is Decision.Remind -> {
                log(EventKind.JUDGMENT, JudgmentRules.RESULT_REMINDED, decision.reason)
                reminderRepository.remind(trigger.contextId, title, decision.reason)
            }

            is Decision.Skip -> log(EventKind.TIME_REACHED, "不提醒", decision.reason)
        }
    }
}
