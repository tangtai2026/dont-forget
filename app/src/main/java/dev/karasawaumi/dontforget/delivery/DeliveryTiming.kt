package dev.karasawaumi.dontforget.delivery

/** 延迟投递的时机规则（规格文档第 5.2 节）。不依赖 Android，方便用自动化测试验证。 */
object DeliveryTiming {
    /** 通知最多推迟的时间。 */
    const val MAX_DELAY_MS = 3 * 60 * 1000L

    /** 等待期间每隔多久查看一次手机是否还在使用。 */
    const val POLL_MS = 1000L

    /**
     * 用户是否正在使用手机：屏幕亮着，并且没有锁屏。
     * 熄屏或锁屏时通知立即发出。
     */
    fun isInUse(interactive: Boolean, keyguardLocked: Boolean): Boolean = interactive && !keyguardLocked

    /**
     * 等到通知可以发出的时刻再返回。
     *
     * @param delayedDelivery 设置里的“延迟投递”是否开启。关闭时不等待。
     * @param decidedAt 判断成立的时刻，推迟的时间从这里开始算。
     * @param now 返回当前时间。
     * @param userActive 每次查询用户是否正在使用手机。
     * @param sleep 按毫秒等待。
     */
    suspend fun awaitDelivery(
        delayedDelivery: Boolean,
        decidedAt: Long,
        now: () -> Long,
        userActive: () -> Boolean,
        sleep: suspend (Long) -> Unit,
    ) {
        if (!delayedDelivery) return
        while (true) {
            val remaining = MAX_DELAY_MS - (now() - decidedAt)
            // 已经推迟到上限：不再等待，直接发出。
            if (remaining <= 0) return
            // 手机熄屏或锁屏：立即发出。
            if (!userActive()) return
            sleep(minOf(POLL_MS, remaining))
        }
    }
}
