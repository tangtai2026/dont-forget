package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.data.ReminderRecordEntity
import dev.karasawaumi.dontforget.logic.DEFAULT_TRIP_KEYWORDS
import dev.karasawaumi.dontforget.logic.HOUR
import dev.karasawaumi.dontforget.logic.isMergeable
import dev.karasawaumi.dontforget.logic.contextIds
import dev.karasawaumi.dontforget.logic.TRIP_LEAD_MS
import dev.karasawaumi.dontforget.logic.CalendarEvent
import dev.karasawaumi.dontforget.logic.mergeItems
import dev.karasawaumi.dontforget.logic.parseKeywords
import dev.karasawaumi.dontforget.logic.tripEvents
import org.junit.Assert.assertEquals
import org.junit.Test

/** 行程事件的识别规则和清单的合并规则。日程和提醒记录都是构造的。 */
class TripRulesTest {

    private val now = 1_700_000_000_000L
    private val keywords = parseKeywords(DEFAULT_TRIP_KEYWORDS)

    private fun event(title: String, hoursLater: Long) = CalendarEvent(title, now + hoursLater * HOUR, now + (hoursLater + 1) * HOUR)

    @Test
    fun `关键词按顿号拆开，空白和多余的逗号被忽略`() {
        assertEquals(listOf("航班", "高铁", "出差"), parseKeywords(" 航班、高铁,, 出差；"))
        assertEquals(emptyList<String>(), parseKeywords(" "))
    }

    @Test
    fun `标题包含关键词的日程是行程事件`() {
        val trip = event("Flight to Beijing 航班", 23)
        val work = event("Weekly meeting", 23)

        assertEquals(listOf(trip), tripEvents(listOf(work, trip), keywords, now))
    }

    @Test
    fun `标题不包含关键词的日程不是行程事件`() {
        assertEquals(emptyList<CalendarEvent>(), tripEvents(listOf(event("Weekly meeting", 23)), keywords, now))
    }

    @Test
    fun `开始时间超过 24 小时的行程还不提醒，已经开始的行程不再提醒`() {
        assertEquals(emptyList<CalendarEvent>(), tripEvents(listOf(event("航班", 25)), keywords, now))
        assertEquals(emptyList<CalendarEvent>(), tripEvents(listOf(event("航班", -1)), keywords, now))
        // 恰好 24 小时之后开始的行程，提醒时间刚到。
        assertEquals(1, tripEvents(listOf(event("航班", 24)), keywords, now).size)
    }

    @Test
    fun `修改关键词后按新的关键词识别`() {
        val trip = event("周末露营", 23)

        assertEquals(listOf(trip), tripEvents(listOf(trip), parseKeywords("露营"), now))
        assertEquals(emptyList<CalendarEvent>(), tripEvents(listOf(trip), keywords, now))
    }

    @Test
    fun `合并清单时名称相同的项只保留一份`() {
        val merged = mergeItems(
            listOf(listOf("证件", "机票", "药品"), listOf("钥匙", "证件", "手机")),
            name = { it },
        )

        assertEquals(listOf("证件", "机票", "药品", "钥匙", "手机"), merged)
    }

    private fun round(contextId: String, minutesAgo: Long, handled: Boolean = false) = ReminderRecordEntity(
        contextId = contextId,
        contextTitle = contextId,
        reason = "测试",
        triggeredAt = now - minutesAgo * 60_000,
        handledAt = if (handled) now else null,
    )

    @Test
    fun `发出不到一小时并且没有处理的一轮提醒可以合并，更久的或已处理的不能`() {
        assertEquals(true, isMergeable(round("trip", 30), now))
        assertEquals(true, isMergeable(round("trip", 60), now))
        assertEquals(false, isMergeable(round("trip", 61), now))
        assertEquals(false, isMergeable(round("trip", 5, handled = true), now))
        assertEquals(false, isMergeable(null, now))
    }

    @Test
    fun `合并后的一轮提醒包含发出它的情境和合并进来的情境`() {
        val record = round("trip", 1).copy(mergedContextIds = "leave_home,arrive_office")

        assertEquals(listOf("trip", "leave_home", "arrive_office"), record.contextIds())
        assertEquals(listOf("trip"), round("trip", 1).contextIds())
    }
}
