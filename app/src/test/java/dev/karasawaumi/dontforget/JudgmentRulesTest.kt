package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.logic.Decision
import dev.karasawaumi.dontforget.logic.JudgmentRules
import dev.karasawaumi.dontforget.logic.TimeTrigger
import dev.karasawaumi.dontforget.logic.dayStart
import dev.karasawaumi.dontforget.logic.nightStart
import dev.karasawaumi.dontforget.logic.sleepDeadline
import dev.karasawaumi.dontforget.logic.wakeDayStart
import org.junit.Assert.assertEquals
import org.junit.Test

private const val MINUTE = 60_000L

class JudgmentRulesTest {

    private val dayStart = 1_000_000_000_000L
    private val now = dayStart + 8 * 60 * MINUTE

    private fun judgment(contextId: String, at: Long, result: String = JudgmentRules.RESULT_REMINDED) =
        EventRecordEntity(
            at = at,
            kind = EventKind.JUDGMENT,
            contextId = contextId,
            contextTitle = contextId,
            result = result,
            reason = "测试",
        )

    private fun decide(
        trigger: TimeTrigger = TimeTrigger.WAKE_FALLBACK,
        enabled: Boolean = true,
        appliesToday: Boolean = true,
        events: List<EventRecordEntity> = emptyList(),
    ): Decision = JudgmentRules.decideAtTime(trigger, now, dayStart, enabled, appliesToday, events)

    @Test
    fun `条件都满足时提醒，原因写的是到达设定时间`() {
        assertEquals(Decision.Remind("到达起床最早时间"), decide())
    }

    @Test
    fun `情境已关闭时不提醒`() {
        assertEquals(Decision.Skip("情境已关闭"), decide(enabled = false))
    }

    @Test
    fun `今天不在适用星期内时不提醒`() {
        assertEquals(Decision.Skip("今天不在适用星期内"), decide(appliesToday = false))
    }

    @Test
    fun `今天已经提醒过时不重复提醒`() {
        val events = listOf(judgment(TimeTrigger.WAKE_FALLBACK.contextId, dayStart + 7 * 60 * MINUTE))

        assertEquals(Decision.Skip("今天已经提醒过"), decide(events = events))
    }

    @Test
    fun `昨天的提醒记录不影响今天`() {
        val events = listOf(judgment(TimeTrigger.WAKE_FALLBACK.contextId, dayStart - MINUTE))

        assertEquals(Decision.Remind("到达起床最早时间"), decide(events = events))
    }

    @Test
    fun `其他情境今天的提醒不影响本情境`() {
        val events = listOf(judgment(TimeTrigger.LEAVE_OFFICE_FALLBACK.contextId, dayStart + MINUTE))

        assertEquals(Decision.Remind("到达起床最早时间"), decide(events = events))
    }

    @Test
    fun `到达时间点的记录不算提醒记录`() {
        val events = listOf(
            EventRecordEntity(
                at = dayStart + MINUTE,
                kind = EventKind.TIME_REACHED,
                contextId = TimeTrigger.WAKE_FALLBACK.contextId,
                contextTitle = "起床",
                result = "不提醒",
                reason = "今天已经提醒过",
            ),
        )

        assertEquals(Decision.Remind("到达起床最早时间"), decide(events = events))
    }

    @Test
    fun `关闭优先于适用星期`() {
        assertEquals(Decision.Skip("情境已关闭"), decide(enabled = false, appliesToday = false))
    }
}

/** 解锁时的判断，以及起床的“当日”如何划分。时间都用构造的数值，起点是某天 0 点。 */
class UnlockRuleTest {

    // 取一个真实日期的 0 点作为起点。
    private val midnight: Long = dayStart(1_000_000_000_000L)
    private val wakeEarliest = 6 * 60
    private val dayStart = midnight + wakeEarliest * MINUTE

    private fun judgment(contextId: String, at: Long) =
        EventRecordEntity(
            at = at,
            kind = EventKind.JUDGMENT,
            contextId = contextId,
            contextTitle = contextId,
            result = JudgmentRules.RESULT_REMINDED,
            reason = "测试",
        )

    private fun unlock(at: Long, events: List<EventRecordEntity> = emptyList(), enabled: Boolean = true) =
        JudgmentRules.decideOnUnlock(
            now = at,
            dayStart = wakeDayStart(at, wakeEarliest),
            enabled = enabled,
            appliesToday = true,
            events = events,
        )

    @Test
    fun `过了起床最早时间后的第一次解锁算起床`() {
        assertEquals(Decision.Remind("当日首次解锁"), unlock(dayStart + MINUTE))
    }

    @Test
    fun `当天已经起过床后不再提醒`() {
        val events = listOf(judgment(ContextIds.WAKE, dayStart + MINUTE))

        assertEquals(Decision.Skip("今天已经提醒过"), unlock(dayStart + 60 * MINUTE, events))
    }

    @Test
    fun `起床最早时间之前的解锁不算起床`() {
        assertEquals(Decision.Skip("还没有到起床最早时间"), unlock(midnight + 5 * 60 * MINUTE))
        assertEquals(Decision.Skip("还没有到起床最早时间"), unlock(dayStart - 1))
    }

    @Test
    fun `跨午夜时仍在使用手机，0 点后的解锁不算起床`() {
        val events = listOf(judgment(ContextIds.WAKE, dayStart - 7 * 60 * MINUTE))

        assertEquals(Decision.Skip("还没有到起床最早时间"), unlock(midnight + 2 * 60 * MINUTE, events))
    }

    @Test
    fun `过了第二天的起床最早时间后重新计算`() {
        val wokeYesterday = judgment(ContextIds.WAKE, dayStart + MINUTE)
        val nextDay = midnight + 24 * 60 * MINUTE

        assertEquals(Decision.Skip("还没有到起床最早时间"), unlock(nextDay + 5 * 60 * MINUTE, listOf(wokeYesterday)))
        assertEquals(
            Decision.Remind("当日首次解锁"),
            unlock(nextDay + wakeEarliest * MINUTE + MINUTE, listOf(wokeYesterday)),
        )
    }

    @Test
    fun `起床最早时间之前的解锁记录不算起床`() {
        val unlockSignal = EventRecordEntity(
            at = midnight + 3 * 60 * MINUTE,
            kind = EventKind.UNLOCK,
            contextId = ContextIds.WAKE,
            contextTitle = "起床",
            result = "收到信号",
            reason = "手机解锁",
        )

        assertEquals(Decision.Remind("当日首次解锁"), unlock(dayStart + MINUTE, listOf(unlockSignal)))
    }

    @Test
    fun `到达起床最早时间的兜底已经提醒过时，之后的解锁不再提醒`() {
        val fallback = judgment(ContextIds.WAKE, dayStart)

        assertEquals(Decision.Skip("今天已经提醒过"), unlock(dayStart + MINUTE, listOf(fallback)))
    }

    @Test
    fun `起床情境关闭或今天不适用时不提醒`() {
        assertEquals(Decision.Skip("情境已关闭"), unlock(dayStart + MINUTE, enabled = false))
        assertEquals(
            Decision.Skip("今天不在适用星期内"),
            JudgmentRules.decideOnUnlock(dayStart + MINUTE, dayStart, enabled = true, appliesToday = false, events = emptyList()),
        )
    }
}

/** 夜间时段的划分、睡前的判断和入睡截止的规则。时间都用构造的数值，起点是某天 0 点。 */
class BedtimeRuleTest {

    private val midnight: Long = dayStart(1_000_000_000_000L)
    private val bedtimePrep = 22 * 60
    private val wakeEarliest = 6 * 60
    private val nightStart = midnight + bedtimePrep * MINUTE
    private val deadline = midnight + 23 * 60 * MINUTE

    private fun record(kind: EventKind, contextId: String, at: Long, result: String = JudgmentRules.RESULT_REMINDED) =
        EventRecordEntity(
            at = at,
            kind = kind,
            contextId = contextId,
            contextTitle = contextId,
            result = result,
            reason = "测试",
        )

    private fun isNight(now: Long, events: List<EventRecordEntity> = emptyList()) =
        JudgmentRules.isNight(now, nightStart(now, bedtimePrep), wakeEarliest, events)

    private fun decide(
        now: Long,
        events: List<EventRecordEntity> = emptyList(),
        deadline: Long = this.deadline,
        enabled: Boolean = true,
        appliesTonight: Boolean = true,
        atHome: Boolean = true,
    ) = JudgmentRules.decideBedtime(
        now = now,
        nightStart = nightStart,
        deadline = deadline,
        enabled = enabled,
        appliesTonight = appliesTonight,
        atHome = atHome,
        events = events,
        remindReason = JudgmentRules.STILLNESS_REASON_PREFIX + "5 分钟",
    )

    @Test
    fun `夜间时段从准备睡觉时间开始，到次日起床为止`() {
        // 白天起床之后、当天的准备睡觉时间之前不是夜间时段。
        val wokeToday = record(EventKind.JUDGMENT, ContextIds.WAKE, midnight + 7 * 60 * MINUTE)
        assertEquals(false, isNight(nightStart - 1, listOf(wokeToday)))
        assertEquals(true, isNight(nightStart, listOf(wokeToday)))
        assertEquals(true, isNight(nightStart + MINUTE, listOf(wokeToday)))

        // 第二天 2 点仍在前一天夜里开始的夜间时段内。
        val nextNight = midnight + 24 * 60 * MINUTE
        assertEquals(nightStart, nightStart(nextNight + 2 * 60 * MINUTE, bedtimePrep))
        assertEquals(true, isNight(nextNight + 2 * 60 * MINUTE))
        // 第二天的准备睡觉时间起，开始新的一段。
        assertEquals(nextNight + bedtimePrep * MINUTE, nightStart(nextNight + bedtimePrep * MINUTE, bedtimePrep))
    }

    @Test
    fun `起床情境触发后夜间时段结束`() {
        val woke = record(EventKind.JUDGMENT, ContextIds.WAKE, nightStart + 7 * 60 * MINUTE)
        assertEquals(true, isNight(nightStart + 60 * MINUTE, listOf(woke)))
        assertEquals(false, isNight(nightStart + 7 * 60 * MINUTE, listOf(woke)))
        // 第二天起床最早时间之前的解锁不算起床，夜间时段继续。
        val earlyUnlock = record(EventKind.UNLOCK, ContextIds.WAKE, nightStart + 3 * 60 * MINUTE, "收到信号")
        assertEquals(true, isNight(nightStart + 3 * 60 * MINUTE, listOf(earlyUnlock)))
    }

    @Test
    fun `起床情境关闭时以起床最早时间之后的第一次解锁作为夜间结束`() {
        val nextWakeEarliest = midnight + 24 * 60 * MINUTE + wakeEarliest * MINUTE
        val unlock = record(EventKind.UNLOCK, ContextIds.WAKE, nextWakeEarliest + MINUTE, "收到信号")
        assertEquals(false, isNight(nextWakeEarliest + MINUTE, listOf(unlock)))
    }

    @Test
    fun `夜间时段内的解锁不结束夜间时段`() {
        // 睡前清单提醒之后又拿起手机，这时仍然是夜间时段。
        val usedPhoneAtNight = record(EventKind.UNLOCK, ContextIds.WAKE, nightStart + 5 * MINUTE, "收到信号")
        assertEquals(true, isNight(nightStart + 5 * MINUTE, listOf(usedPhoneAtNight)))
        assertEquals(nightStart, nightStart(nightStart + 5 * MINUTE, bedtimePrep))
    }

    @Test
    fun `还没有过入睡截止时间且今晚没有提醒过时提醒`() {
        assertEquals(Decision.Remind("手机熄屏并静置了 5 分钟"), decide(nightStart + 5 * MINUTE))
        assertEquals(Decision.Remind("手机熄屏并静置了 5 分钟"), decide(deadline))
    }

    @Test
    fun `过了入睡截止时间后这一轮放弃，不再提醒`() {
        assertEquals(Decision.Skip(JudgmentRules.BEDTIME_ABANDONED), decide(deadline + 1))
        // 即使情境已关闭，记录的原因也是入睡截止。
        assertEquals(Decision.Skip(JudgmentRules.BEDTIME_ABANDONED), decide(deadline + 1, enabled = false))
    }

    @Test
    fun `提醒过之后，不论有没有处理，今晚都不再提醒`() {
        val reminded = record(EventKind.JUDGMENT, ContextIds.BEDTIME, nightStart + 5 * MINUTE)
        assertEquals(Decision.Skip("今晚已经提醒过"), decide(nightStart + 20 * MINUTE, listOf(reminded)))

        // 前一天夜里的提醒不影响今天。
        val yesterday = record(EventKind.JUDGMENT, ContextIds.BEDTIME, nightStart - MINUTE)
        assertEquals(Decision.Remind("手机熄屏并静置了 5 分钟"), decide(nightStart + MINUTE, listOf(yesterday)))
    }

    @Test
    fun `睡前情境关闭或今晚不在适用星期内时不提醒`() {
        assertEquals(Decision.Skip("情境已关闭"), decide(nightStart + MINUTE, enabled = false))
        assertEquals(Decision.Skip("今晚不在适用星期内"), decide(nightStart + MINUTE, appliesTonight = false))
    }

    @Test
    fun `没有身体活动权限时在准备睡觉时间提醒一次`() {
        val fallback = JudgmentRules.decideBedtime(
            now = nightStart,
            nightStart = nightStart,
            deadline = deadline,
            enabled = true,
            appliesTonight = true,
            atHome = true,
            events = emptyList(),
            remindReason = TimeTrigger.BEDTIME_FALLBACK.reason,
        )
        assertEquals(Decision.Remind("到达准备睡觉时间"), fallback)
    }

    @Test
    fun `手机不在家时不提醒睡前清单`() {
        assertEquals(Decision.Skip(JudgmentRules.NOT_AT_HOME), decide(nightStart + 5 * MINUTE, atHome = false))
        // 情境关闭时的原因仍然是情境已关闭。
        assertEquals(Decision.Skip("情境已关闭"), decide(nightStart + MINUTE, enabled = false, atHome = false))
        // 这一轮已经提醒过之后又外出，原因仍然是已经提醒过。
        val reminded = record(EventKind.JUDGMENT, ContextIds.BEDTIME, nightStart + 5 * MINUTE)
        assertEquals(Decision.Skip("今晚已经提醒过"), decide(nightStart + 20 * MINUTE, listOf(reminded), atHome = false))
    }

    @Test
    fun `入睡截止时间与准备睡觉时间在同一天`() {
        assertEquals(deadline, sleepDeadline(nightStart, 23 * 60))
    }
}
