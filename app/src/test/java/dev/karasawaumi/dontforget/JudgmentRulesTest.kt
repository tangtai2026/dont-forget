package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.logic.Decision
import dev.karasawaumi.dontforget.logic.JudgmentRules
import dev.karasawaumi.dontforget.logic.TimeTrigger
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
