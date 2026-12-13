package dev.karasawaumi.dontforget.logic

import dev.karasawaumi.dontforget.data.Mark

/** 静默运行的规则（规格文档第 8 节）。只做计算，不依赖 Android，方便用自动化测试验证。 */
object QuietRunRules {
    /** 默认的静默运行期。 */
    const val DURATION_DAYS = 7

    /** 静默运行期的长度，从开始时刻算起。 */
    val DURATION_MS: Long = DURATION_DAYS * 24 * 60 * 60 * 1000L

    /** 建议的准确率门槛。 */
    const val RECOMMENDED_ACCURACY = 0.9

    /**
     * 是否不发送通知。静默运行开启期间只记录判断，通知一律不发出；
     * 静默运行期结束后由用户决定是否开启通知，用户关闭之前仍然不发出。
     */
    fun suppressesNotifications(enabled: Boolean): Boolean = enabled

    /** 静默运行期是否已经结束。关闭静默运行时不看期限。 */
    fun periodEnded(enabled: Boolean, startedAt: Long, now: Long): Boolean =
        enabled && now - startedAt >= DURATION_MS

    /**
     * 判断准确率：标记为“对”的条数占已标记条数的比例（规格文档第 7 节）。
     * 还没有任何标记时返回 null。
     */
    fun accuracy(marks: List<Mark?>): Double? {
        val marked = marks.filterNotNull()
        if (marked.isEmpty()) return null
        return marked.count { it == Mark.CORRECT }.toDouble() / marked.size
    }
}
