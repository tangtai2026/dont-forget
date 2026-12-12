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

    /** 只在没有身体活动权限、无法判断静置时使用（规格文档第 4.3 节）。 */
    BEDTIME_FALLBACK(ContextIds.BEDTIME, "到达准备睡觉时间", { it.bedtimePrepMinutes }),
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
        if (hasRemindedSince(events, trigger.contextId, dayStart, now)) return Decision.Skip("今天已经提醒过")
        return Decision.Remind(trigger.reason)
    }

    /** 解锁触发起床的原因，写进判断记录和通知。 */
    const val UNLOCK_REASON = "当日首次解锁"

    /**
     * 手机解锁时的判断：过了起床最早时间后的第一次解锁算起床（规格文档第 3.3 节第 4 条）。
     * 只依赖传入的记录，可以用构造的记录来测试。
     *
     * @param dayStart 以起床最早时间为界，now 所属的这一天的起点。null 表示还没有到起床最早时间
     * @param events 这一天之内的记录
     */
    fun decideOnUnlock(
        now: Long,
        dayStart: Long?,
        enabled: Boolean,
        appliesToday: Boolean,
        events: List<EventRecordEntity>,
    ): Decision {
        // 0 点到起床最早时间之间的解锁不算起床。
        if (dayStart == null) return Decision.Skip("还没有到起床最早时间")
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesToday) return Decision.Skip("今天不在适用星期内")
        // 已经起过床，之后的解锁不再提醒。
        if (hasRemindedSince(events, ContextIds.WAKE, dayStart, now)) return Decision.Skip("今天已经提醒过")
        return Decision.Remind(UNLOCK_REASON)
    }

    /** 熄屏并静置触发的睡前原因，写进判断记录和通知。 */
    const val STILLNESS_REASON_PREFIX = "手机熄屏并静置了 "

    /** 规格文档第 5.5 节的睡前保护：过了入睡截止时间，这一轮放弃。 */
    const val BEDTIME_ABANDONED = "已过入睡截止时间，本轮放弃"

    /** 睡前情境要求手机在家；不在家时不提醒的原因。 */
    const val NOT_AT_HOME = "不在家"

    /**
     * 夜间时段：从准备睡觉时间起，到之后的第一次起床为止（规格文档第 7.3 节）。
     * 起床之后夜间时段结束，直到下一次准备睡觉时间。
     *
     * @param nightStart 这一段夜间时段的起点，即最近的一次准备睡觉时间
     * @param events nightStart 之后的全部记录
     */
    fun isNight(
        now: Long,
        nightStart: Long,
        wakeEarliestMinutes: Int,
        events: List<EventRecordEntity>,
    ): Boolean {
        val wokeUp = events.any {
            it.at in nightStart..now && (
                // 起床情境触发过。
                (it.kind == EventKind.JUDGMENT && it.contextId == ContextIds.WAKE && it.result == RESULT_REMINDED) ||
                    // 起床情境关闭时不会有起床的判断，这时以起床最早时间之后的第一次解锁作为夜间结束。
                    // 夜里 0 点到起床最早时间之间的解锁不算，所以要求这次解锁所属的“起床日”在夜间开始之后。
                    (it.kind == EventKind.UNLOCK && (wakeDayStart(it.at, wakeEarliestMinutes) ?: Long.MIN_VALUE) > nightStart)
                )
        }
        return !wokeUp
    }

    /**
     * 睡前情境的判断：这一轮夜里还没有提醒过，并且还没有过入睡截止时间时才提醒。
     * 只依赖传入的记录，可以用构造的记录来测试。
     *
     * @param nightStart 这一轮的起点，即准备睡觉时间
     * @param deadline 这一轮的入睡截止时间
     * @param appliesTonight nightStart 所在的一天是否在适用星期内。睡前可以跨过 0 点，所以不用当天的适用星期
     * @param events nightStart 之后的记录
     * @param remindReason 提醒时写进判断记录和通知的触发原因
     * @param atHome 手机现在是否在家。睡前情境要求“在家”（规格文档第 3.2 节的 T6）
     */
    fun decideBedtime(
        now: Long,
        nightStart: Long,
        deadline: Long,
        enabled: Boolean,
        appliesTonight: Boolean,
        atHome: Boolean,
        events: List<EventRecordEntity>,
        remindReason: String,
    ): Decision {
        if (now > deadline) return Decision.Skip(BEDTIME_ABANDONED)
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesTonight) return Decision.Skip("今晚不在适用星期内")
        // 睡前清单提醒过就不再提醒，不论用户有没有处理它。
        if (hasRemindedSince(events, ContextIds.BEDTIME, nightStart, now)) return Decision.Skip("今晚已经提醒过")
        if (!atHome) return Decision.Skip(NOT_AT_HOME)
        return Decision.Remind(remindReason)
    }

    /** dayStart 到 now 之间，这个情境是否已经提醒过。 */
    internal fun hasRemindedSince(events: List<EventRecordEntity>, contextId: String, dayStart: Long, now: Long): Boolean =
        events.any {
            it.kind == EventKind.JUDGMENT &&
                it.contextId == contextId &&
                it.result == RESULT_REMINDED &&
                it.at in dayStart..now
        }
}
