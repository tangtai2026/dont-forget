package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.delivery.DeliveryTiming
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 延迟投递的时机规则（规格文档第 5.2 节）。
 * 时间和用户是否在使用手机都是模拟的：每等待 1 秒，模拟时钟前进 1 秒。
 */
class DeliveryTimingTest {

    private val decidedAt = 1_700_000_000_000L

    /** 用户从判断成立起持续使用手机 useMs 这么久，之后熄屏。返回通知是在判断成立后多久发出的。 */
    private suspend fun deliverAfter(delayedDelivery: Boolean, useMs: Long): Long {
        var clock = decidedAt
        val sleeps = mutableListOf<Long>()
        DeliveryTiming.awaitDelivery(
            delayedDelivery = delayedDelivery,
            decidedAt = decidedAt,
            now = { clock },
            userActive = { clock - decidedAt < useMs },
            sleep = { ms ->
                sleeps += ms
                clock += ms
            },
        )
        return clock - decidedAt
    }

    @Test
    fun `熄屏或锁屏时不需要等待`() {
        assertFalse(DeliveryTiming.isInUse(interactive = false, keyguardLocked = false))
        assertFalse(DeliveryTiming.isInUse(interactive = true, keyguardLocked = true))
        assertFalse(DeliveryTiming.isInUse(interactive = false, keyguardLocked = true))
    }

    @Test
    fun `屏幕亮着并且没有锁屏时算正在使用`() {
        assertTrue(DeliveryTiming.isInUse(interactive = true, keyguardLocked = false))
    }

    @Test
    fun `关闭延迟投递时立即发出`() {
        assertEquals(0L, runBlocking { deliverAfter(delayedDelivery = false, useMs = 10 * 60 * 1000L) })
    }

    @Test
    fun `判断成立时手机已经熄屏则立即发出`() {
        assertEquals(0L, runBlocking { deliverAfter(delayedDelivery = true, useMs = 0) })
    }

    @Test
    fun `正在使用手机时等到熄屏后再发出`() {
        // 每秒查看一次，所以熄屏后最多再等一秒。
        assertEquals(38_000L, runBlocking { deliverAfter(delayedDelivery = true, useMs = 37_500L) })
    }

    @Test
    fun `一直使用手机时最多推迟三分钟`() {
        assertEquals(3 * 60 * 1000L, runBlocking { deliverAfter(delayedDelivery = true, useMs = 30 * 60 * 1000L) })
    }
}
