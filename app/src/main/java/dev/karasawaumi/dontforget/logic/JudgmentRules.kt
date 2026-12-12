package dev.karasawaumi.dontforget.logic

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.data.SettingsEntity

/** 用闹钟触发判断的三个时间点。 */
enum class TimeTrigger(val contextId: String, val reason: String, val minutesOf: (SettingsEntity) -> Int) {
    /** 规格文档第 5.4 节：到起床最早时间仍未解锁，在该时间提醒一次。 */
    WAKE_FALLBACK(ContextIds.WAKE, "到达起床最早时间", { it.wakeEarliestMinutes }),

    LEAVE_OFFICE_FALLBACK(ContextIds.LEAVE_OFFICE, "到达下班兜底时间", { it.leaveOfficeFallbackMinutes }),

    /** 只在出门兜底开启时使用。 */
    LEAVE_HOME_FALLBACK(ContextIds.LEAVE_HOME, "到达出门兜底时间", { it.leaveHomeFallbackMinutes }),
}

/** 一次判断的结论。 */
sealed interface Decision {
    /** 情境发生了，发出提醒。reason 是写进判断记录和通知的触发原因。 */
    data class Remind(val reason: String) : Decision

    /** 不提醒。reason 是不提醒的原因。 */
    data class Skip(val reason: String) : Decision
}

/**
 * 到达设定时间时的判断规则。只依赖传入的记录，可以用构造的记录来测试。
 *
 * @param dayStart 当天 0 点的时间，之前的记录不算“当天”
 * @param events 当天的全部记录
 */
object JudgmentRules {
    /** 情境发生了并已提醒的记录。 */
    const val RESULT_REMINDED = "已提醒"

    fun decideAtTime(
        trigger: TimeTrigger,
        now: Long,
        dayStart: Long,
        enabled: Boolean,
        appliesToday: Boolean,
        events: List<EventRecordEntity>,
    ): Decision {
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesToday) return Decision.Skip("今天不在适用星期内")
        // 当天这个情境已经发生过转移，就不再提醒。
        val happenedToday = events.any {
            it.kind == EventKind.JUDGMENT &&
                it.contextId == trigger.contextId &&
                it.result == RESULT_REMINDED &&
                it.at in dayStart..now
        }
        if (happenedToday) return Decision.Skip("今天已经提醒过")
        return Decision.Remind(trigger.reason)
    }
}
