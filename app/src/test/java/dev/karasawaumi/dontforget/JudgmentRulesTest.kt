package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.logic.Decision
import dev.karasawaumi.dontforget.logic.JudgmentRules
import dev.karasawaumi.dontforget.logic.TimeTrigger
import dev.karasawaumi.dontforget.logic.dayStart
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
