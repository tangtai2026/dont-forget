package dev.karasawaumi.dontforget.logic

import java.util.Calendar

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

/** now 所在这一天 0 点的时间。 */
internal fun dayStart(now: Long): Long = Calendar.getInstance().apply {
    timeInMillis = now
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** 今天的某个时刻，minutes 是从 0 点起的分钟数。 */
internal fun atToday(minutes: Int): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, minutes / 60)
    set(Calendar.MINUTE, minutes % 60)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/**
 * 以起床最早时间为界，now 所属的一天从哪一次起床最早时间开始（规格文档第 3.3 节第 4 条）。
 * 返回 null 表示 now 还没有到当天的起床最早时间，它仍属于前一天。
 */
internal fun wakeDayStart(now: Long, wakeEarliestMinutes: Int): Long? {
    val today = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, wakeEarliestMinutes / 60)
        set(Calendar.MINUTE, wakeEarliestMinutes % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return if (today <= now) today else null
}

/** 今天是星期几：周一为 0，周日为 6，与 ContextSettingEntity 的适用星期对应。 */
internal fun todayIndex(): Int = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7
