package dev.karasawaumi.dontforget.logic

import dev.karasawaumi.dontforget.data.ReminderRecordEntity

/** 规格文档第 3.4 节：行程关键词的默认值，各关键词之间用顿号分隔。 */
const val DEFAULT_TRIP_KEYWORDS = "航班、高铁、火车、出差、旅行"

/** “出远门”在行程事件开始之前多久提醒。 */
val TRIP_LEAD_MS = 24 * 60 * 60 * 1000L

/** 两轮提醒相隔不超过这么久，并且都还没有处理时，认为是“同时发生”，合并为一份清单。 */
val MERGE_WINDOW_MS = 60 * 60 * 1000L

/** 把设置里的关键词文字拆成一个个关键词。没有内容时返回空列表。 */
fun parseKeywords(text: String): List<String> =
    text.split('、', ',', '，', ';', '；', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }

/**
 * 标题包含关键词、并且在提醒提前量之内开始的行程事件，按开始时间先后排列。
 * 已经开始的事件不再提醒。
 */
fun tripEvents(events: List<CalendarEvent>, keywords: List<String>, now: Long, leadMs: Long = TRIP_LEAD_MS): List<CalendarEvent> =
    sortEvents(events).filter { event ->
        event.begin > now && event.begin - leadMs <= now && keywords.any { event.title.contains(it) }
    }

/** 行程事件的提醒原因，同一条行程每次写法相同，用来避免重复提醒。 */
fun tripReason(event: CalendarEvent): String =
    "日程“${eventTitle(event)}”将在 ${java.time.Instant.ofEpochMilli(event.begin).atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("M月d日 HH:mm"))} 开始"

/** 把几份清单合并成一份：按先后顺序排列，名称相同的只保留第一条。 */
fun <T> mergeItems(lists: List<List<T>>, name: (T) -> String): List<T> {
    val seen = HashSet<String>()
    return lists.flatten().filter { seen.add(name(it)) }
}

/** 一小时的毫秒数。 */
val HOUR = 60 * 60 * 1000L

/** 这一轮提醒还没有处理，并且发出不久，可以与同一时间的另一类情境合并。 */
fun isMergeable(record: ReminderRecordEntity?, now: Long): Boolean =
    record != null && record.handledAt == null && now - record.triggeredAt <= MERGE_WINDOW_MS

/** 这一轮提醒里包含的情境编号，第一个是发出它的情境。 */
fun ReminderRecordEntity.contextIds(): List<String> =
    (listOf(contextId) + (mergedContextIds ?: "").split(',')).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
