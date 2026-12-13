package dev.karasawaumi.dontforget.logic

import dev.karasawaumi.dontforget.data.Handling
import dev.karasawaumi.dontforget.data.Mark

/**
 * 规格文档第 2 节中可以从记录算出的三个比例。只做计算，不依赖 Android。
 * 漏报没有留下任何记录，无法算出，所以不在这里。
 */
object ReminderStats {
    /** 处理率：已经处理（完成、跳过或不该提醒）的提醒占全部提醒的比例。没有提醒时返回 null。 */
    fun handledRatio(handlings: List<Handling?>): Double? = ratio(handlings) { it != null }

    /** 跳过率：被跳过的提醒占全部提醒的比例。没有提醒时返回 null。 */
    fun skippedRatio(handlings: List<Handling?>): Double? = ratio(handlings) { it == Handling.SKIP }

    /** 误报率：已标记的判断中标记为“不对”的比例。还没有标记时返回 null。 */
    fun falseAlarmRatio(marks: List<Mark?>): Double? =
        QuietRunRules.accuracy(marks)?.let { 1 - it }

    private fun <T> ratio(items: List<T>, matches: (T) -> Boolean): Double? {
        if (items.isEmpty()) return null
        return items.count(matches).toDouble() / items.size
    }
}
