package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.data.Mark
import dev.karasawaumi.dontforget.logic.QuietRunRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 静默运行的规则（规格文档第 8 节）。时间都是构造的。 */
class QuietRunRulesTest {

    private val startedAt = 1_700_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    @Test
    fun `静默运行期间不满七天时期限没有结束`() {
        assertFalse(QuietRunRules.periodEnded(enabled = true, startedAt = startedAt, now = startedAt + 7 * day - 1))
    }

    @Test
    fun `从开始时刻起满七天时期限结束`() {
        assertTrue(QuietRunRules.periodEnded(enabled = true, startedAt = startedAt, now = startedAt + 7 * day))
    }

    @Test
    fun `关闭静默运行时不看期限，也不拦截通知`() {
        assertFalse(QuietRunRules.periodEnded(enabled = false, startedAt = startedAt, now = startedAt + 30 * day))
        assertFalse(QuietRunRules.suppressesNotifications(enabled = false))
    }

    @Test
    fun `静默运行期间不发送通知，期满后用户关闭之前也不发送`() {
        assertTrue(QuietRunRules.suppressesNotifications(enabled = true))
    }

    @Test
    fun `准确率是标记为对的条数占已标记条数的比例`() {
        val marks = listOf(Mark.CORRECT, Mark.WRONG, Mark.CORRECT, null)

        assertEquals(2.0 / 3, QuietRunRules.accuracy(marks)!!, 1e-9)
    }

    @Test
    fun `一条对一条不对时准确率是百分之五十`() {
        assertEquals(0.5, QuietRunRules.accuracy(listOf(Mark.CORRECT, Mark.WRONG))!!, 1e-9)
    }

    @Test
    fun `还没有标记时没有准确率`() {
        assertNull(QuietRunRules.accuracy(listOf(null, null)))
        assertNull(QuietRunRules.accuracy(emptyList()))
    }
}
