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

/** 与 now 在同一天的某个时刻，minutes 是从 0 点起的分钟数。 */
internal fun sameDayAt(now: Long, minutes: Int): Long = Calendar.getInstance().apply {
    timeInMillis = now
    set(Calendar.HOUR_OF_DAY, minutes / 60)
    set(Calendar.MINUTE, minutes % 60)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/**
 * 夜间时段的起点：now 之前（含）最近的一次准备睡觉时间（规格文档第 7.3 节）。
 * now 还没有到当天的准备睡觉时间时，now 属于前一天夜里开始的夜间时段。
 */
internal fun nightStart(now: Long, bedtimePrepMinutes: Int): Long {
    val today = sameDayAt(now, bedtimePrepMinutes)
    if (today <= now) return today
    return Calendar.getInstance().apply {
        timeInMillis = today
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis
}

/** 一轮睡前的入睡截止时间，与这一轮的起点在同一天。 */
internal fun sleepDeadline(bedtimeNightStart: Long, sleepDeadlineMinutes: Int): Long =
    sameDayAt(bedtimeNightStart, sleepDeadlineMinutes)

/** at 这一天是星期几：周一为 0，周日为 6，与 ContextSettingEntity 的适用星期对应。 */
internal fun dayIndexOf(at: Long): Int = Calendar.getInstance().apply { timeInMillis = at }
    .let { (it.get(Calendar.DAY_OF_WEEK) + 5) % 7 }

/** at 是一天中的第几分钟，与午休时段等设置的表示方式一致。 */
internal fun minutesOfDay(at: Long): Int = Calendar.getInstance().apply { timeInMillis = at }
    .let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

/** 今天是星期几：周一为 0，周日为 6，与 ContextSettingEntity 的适用星期对应。 */
internal fun todayIndex(): Int = dayIndexOf(System.currentTimeMillis())
