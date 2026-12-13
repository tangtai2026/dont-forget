package dev.karasawaumi.dontforget.logic

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 系统日历里的一个日程。allDay 为真时它占用一整天，没有具体的起止时刻。 */
data class CalendarEvent(
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean = false,
)

/** 日程的显示顺序：全天日程排在最前面，其余按开始时间先后。 */
internal fun sortEvents(events: List<CalendarEvent>): List<CalendarEvent> =
    events.sortedWith(compareBy({ !it.allDay }, { it.begin }))

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

private fun timeText(at: Long): String =
    timeFormat.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

/** 日程的时间文字，例如“09:00-10:00”；全天日程写“全天”。 */
internal fun eventTimeText(event: CalendarEvent): String =
    if (event.allDay) "全天" else "${timeText(event.begin)}-${timeText(event.end)}"

/** 日程的标题。没有标题时写“无标题”，避免显示为空。 */
internal fun eventTitle(event: CalendarEvent): String = event.title.trim().ifEmpty { "无标题" }
