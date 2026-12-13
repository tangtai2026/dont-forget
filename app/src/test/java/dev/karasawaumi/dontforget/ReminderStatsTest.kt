package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.data.Handling
import dev.karasawaumi.dontforget.data.Mark
import dev.karasawaumi.dontforget.logic.ReminderStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 规格文档第 2 节中可以从记录算出的比例。 */
class ReminderStatsTest {

    @Test
    fun `处理率是已经处理的提醒占全部提醒的比例`() {
        val handlings = listOf(Handling.DONE, null, Handling.SKIP, Handling.SHOULD_NOT_REMIND)

        assertEquals(0.75, ReminderStats.handledRatio(handlings)!!, 1e-9)
    }

    @Test
    fun `跳过率是被跳过的提醒占全部提醒的比例`() {
        val handlings = listOf(Handling.SKIP, null, Handling.SKIP, Handling.DONE)

        assertEquals(0.5, ReminderStats.skippedRatio(handlings)!!, 1e-9)
    }

    @Test
    fun `没有任何提醒时没有处理率和跳过率`() {
        assertNull(ReminderStats.handledRatio(emptyList()))
        assertNull(ReminderStats.skippedRatio(emptyList()))
    }

    @Test
    fun `误报率是已标记的判断中标记为不对的比例`() {
        val marks = listOf(Mark.CORRECT, Mark.WRONG, Mark.WRONG, null)

        assertEquals(2.0 / 3, ReminderStats.falseAlarmRatio(marks)!!, 1e-9)
    }

    @Test
    fun `还没有标记时没有误报率`() {
        assertNull(ReminderStats.falseAlarmRatio(listOf(null, null)))
    }
}
