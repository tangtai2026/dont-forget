package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.logic.CalendarEvent
import dev.karasawaumi.dontforget.logic.eventTimeText
import dev.karasawaumi.dontforget.logic.eventTitle
import dev.karasawaumi.dontforget.logic.sortEvents
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** 日程的排序和显示文字。日程是构造的，时间按 UTC 写，断言时按设备时区换算。 */
class CalendarEventsTest {

    private val zone = ZoneId.systemDefault()

    private fun at(hour: Int, minute: Int = 0): Long =
        LocalDate.of(2026, 12, 13).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun timeText(hour: Int, minute: Int = 0): String = String.format("%02d:%02d", hour, minute)

    @Test
    fun `日程按开始时间先后排列`() {
        val lunch = CalendarEvent("Lunch", at(13), at(14))
        val meeting = CalendarEvent("Meeting", at(9), at(10))
        val tea = CalendarEvent("Tea", at(9, 30), at(10))

        assertEquals(listOf(meeting, tea, lunch), sortEvents(listOf(lunch, tea, meeting)))
    }

    @Test
    fun `全天日程排在最前面`() {
        val meeting = CalendarEvent("Meeting", at(9), at(10))
        val allDay = CalendarEvent("Holiday", at(0), at(23), allDay = true)

        assertEquals(listOf(allDay, meeting), sortEvents(listOf(meeting, allDay)))
    }

    @Test
    fun `日程的时间写成起止时刻`() {
        val event = CalendarEvent("Meeting", at(9), at(10, 30))

        assertEquals("${timeText(9)}-${timeText(10, 30)}", eventTimeText(event))
    }

    @Test
    fun `全天日程的时间写全天`() {
        val event = CalendarEvent("Holiday", at(0), at(23), allDay = true)

        assertEquals("全天", eventTimeText(event))
    }

    @Test
    fun `日程没有标题时写无标题`() {
        assertEquals("无标题", eventTitle(CalendarEvent("  ", at(9), at(10))))
        assertEquals("Meeting", eventTitle(CalendarEvent(" Meeting ", at(9), at(10))))
    }
}
