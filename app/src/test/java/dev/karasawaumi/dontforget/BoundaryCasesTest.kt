package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.ContextSettingEntity
import dev.karasawaumi.dontforget.data.appliesOn
import dev.karasawaumi.dontforget.logic.Decision
import dev.karasawaumi.dontforget.logic.JudgmentRules
import dev.karasawaumi.dontforget.logic.PlaceReading
import dev.karasawaumi.dontforget.logic.PlaceRules
import dev.karasawaumi.dontforget.logic.PlaceState
import dev.karasawaumi.dontforget.logic.PlaceTracker
import dev.karasawaumi.dontforget.logic.dayStart
import dev.karasawaumi.dontforget.logic.wakeDayStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 规格文档第 14 节六种边界情况的回放。每一条对应表格里的一行，
 * 按事情发生的顺序把读数和记录依次交给判断规则，核对每一步的结论。
 */
class BoundaryCasesTest {

    private val dayStart: Long = 1_700_000_000_000L
    private val debounce = 2 * MINUTE
    private val homeWait = 10 * MINUTE

    private fun at(hour: Int, minute: Int = 0): Long = dayStart + (hour * 60 + minute) * MINUTE

    private fun minuteOfDay(time: Long): Int = (((time - dayStart) / MINUTE).toInt() % (24 * 60))

    private fun leaveOffice(time: Long, enabled: Boolean = true, appliesToday: Boolean = true): Decision {
        val start = 12 * 60
        val end = 14 * 60
        return PlaceRules.decideLeaveOffice(time, dayStart, PlaceRules.isLunchTime(minuteOfDay(time), start, end), enabled, appliesToday, emptyList(), PlaceRules.LEAVE_OFFICE_REASON)
    }

    private fun arriveOffice(time: Long, enabled: Boolean = true, appliesToday: Boolean = true): Decision =
        PlaceRules.decideArriveOffice(time, at(8), enabled, appliesToday, emptyList(), PlaceRules.ARRIVE_OFFICE_REASON)

    @Test
    fun `午休时离开公司不触发下班清单，下午和晚上离开才触发`() {
        assertEquals(Decision.Skip("午休时段内"), leaveOffice(at(12, 0)))
        assertEquals(Decision.Skip("午休时段内"), leaveOffice(at(13, 30)))
        assertEquals(Decision.Remind("下班"), leaveOffice(at(14, 0)))
        assertEquals(Decision.Remind("下班"), leaveOffice(at(18, 0)))
    }

    @Test
    fun `短时间外出后返回：出门清单照常触发，到家后持续在家满 10 分钟才触发回家清单`() {
        val tracker = PlaceTracker(PlaceState.AT_HOME)
        // 在家 -> 外出：离开家的范围持续达到位置防抖时长。
        assertNull(tracker.onReading(PlaceReading(at(9), insideHome = false), debounce))
        val leave = tracker.onReading(PlaceReading(at(9, 2), insideHome = false), debounce)
        assertTrue(leave!!.leavesHome)
        assertEquals(PlaceState.OUT, tracker.state)
        assertEquals(Decision.Remind("离开家"), PlaceRules.decideLeaveHome(at(9, 2), dayStart, at(8), true, true, emptyList(), PlaceRules.LEAVE_HOME_REASON))

        // 外出 -> 在家：只持续了 8 分钟就又外出，不触发回家清单。
        assertNull(tracker.onReading(PlaceReading(at(9, 10), insideHome = true), debounce, homeWait))
        assertNull(tracker.onReading(PlaceReading(at(9, 18), insideHome = true), debounce, homeWait))
        assertEquals(PlaceState.OUT, tracker.state)
        assertNull(tracker.onReading(PlaceReading(at(9, 19), insideHome = false), debounce, homeWait))
        assertEquals(PlaceState.OUT, tracker.state)

        // 再次到家，持续满 10 分钟才转为在家。
        assertNull(tracker.onReading(PlaceReading(at(9, 20), insideHome = true), debounce, homeWait))
        assertNull(tracker.onReading(PlaceReading(at(9, 29), insideHome = true), debounce, homeWait))
        assertEquals(PlaceState.OUT, tracker.state)
        val arrive = tracker.onReading(PlaceReading(at(9, 30), insideHome = true), debounce, homeWait)
        assertTrue(arrive!!.arrivesHome)
        assertFalse(arrive.leavesHome)
        assertEquals(PlaceState.AT_HOME, tracker.state)
        assertEquals(Decision.Remind("到家"), PlaceRules.decideArriveHome(at(9, 30), at(9, 2), true, true, emptyList(), PlaceRules.ARRIVE_HOME_REASON))
    }

    @Test
    fun `请假或居家办公：到公司和下班默认只在周一到周五触发，用户可以暂时关闭`() {
        val arriveDays = ContextSettingEntity(ContextIds.ARRIVE_OFFICE, ContextSettingEntity.defaultWeekDays(ContextIds.ARRIVE_OFFICE))
        val leaveDays = ContextSettingEntity(ContextIds.LEAVE_OFFICE, ContextSettingEntity.defaultWeekDays(ContextIds.LEAVE_OFFICE))
        // 周六、周日不在默认的适用星期内。
        assertFalse(arriveDays.appliesOn(5))
        assertFalse(arriveDays.appliesOn(6))
        assertFalse(leaveDays.appliesOn(5))
        assertFalse(leaveDays.appliesOn(6))
        for (mondayToFriday in 0..4) {
            assertTrue(arriveDays.appliesOn(mondayToFriday))
            assertTrue(leaveDays.appliesOn(mondayToFriday))
        }
        // 其他情境每天都适用。
        assertTrue(ContextSettingEntity(ContextIds.LEAVE_HOME, ContextSettingEntity.defaultWeekDays(ContextIds.LEAVE_HOME)).appliesOn(6))

        // 周六到公司、离开公司：都不提醒。
        val saturday = arriveDays.appliesOn(5)
        assertEquals(Decision.Skip("今天不在适用星期内"), arriveOffice(at(9), appliesToday = saturday))
        assertEquals(Decision.Skip("今天不在适用星期内"), leaveOffice(at(18), appliesToday = saturday))
        // 工作日居家办公，用户暂时关闭这两个情境。
        assertEquals(Decision.Skip("情境已关闭"), arriveOffice(at(9), enabled = false))
        assertEquals(Decision.Skip("情境已关闭"), leaveOffice(at(18), enabled = false))
    }

    @Test
    fun `加班到很晚：下班清单照常触发，回家清单不受时间限制`() {
        assertEquals(Decision.Remind("下班"), leaveOffice(at(23, 30)))
        // 离开公司后一直在外，到次日 1 点才到家。
        val nextDayOne = dayStart + 25 * 60 * MINUTE
        assertEquals(Decision.Remind("到家"), PlaceRules.decideArriveHome(nextDayOne, at(23, 30), true, true, emptyList(), PlaceRules.ARRIVE_HOME_REASON))
    }

    @Test
    fun `手机没电、重启或被强制停止后，只确定当前状态，不为错过的情境补发提醒`() {
        // 恢复时人已经在公司：只确定“在公司”，不补发出门、到公司。
        val atOffice = PlaceTracker(PlaceRules.initialState(insideHome = false, insideOffice = true))
        assertEquals(PlaceState.AT_OFFICE, atOffice.state)
        for (minute in 0..5) {
            assertNull(atOffice.onReading(PlaceReading(at(14) + minute * MINUTE, insideHome = false, insideOffice = true), debounce))
        }
        assertEquals(PlaceState.AT_OFFICE, atOffice.state)

        // 恢复时位置读不到：之后的读数只确定状态，读数持续达到位置防抖时长时返回的转移不带任何清单的标记。
        val unknown = PlaceTracker(PlaceRules.initialState(insideHome = null))
        var settled: PlaceTracker.Transition? = null
        for (minute in 0..5) {
            val transition = unknown.onReading(PlaceReading(at(14) + minute * MINUTE, insideHome = false), debounce)
            // 状态确定之后，之后的读数不再产生转移。
            if (transition != null) assertNull(settled)
            if (transition != null) settled = transition
        }
        assertEquals(PlaceState.OUT, unknown.state)
        assertFalse(settled!!.leavesHome)
        assertFalse(settled.arrivesHome)
        assertFalse(settled.arrivesOffice)
        assertFalse(settled.leavesOffice)

        // 恢复时人已不在家：之后一直在外，状态不变，没有转移，也就不会调用出门清单的判断。
        val out = PlaceTracker(PlaceRules.initialState(insideHome = false))
        for (minute in 0..10) {
            assertNull(out.onReading(PlaceReading(at(14) + minute * MINUTE, insideHome = false), debounce))
        }
        assertEquals(PlaceState.OUT, out.state)
    }

    @Test
    fun `跨午夜时仍在使用手机：0 点到起床最早时间之间的解锁不算起床`() {
        val midnight = dayStart(1_700_000_000_000L)
        val wakeEarliest = 6 * 60
        fun unlock(time: Long) = JudgmentRules.decideOnUnlock(
            now = time,
            dayStart = wakeDayStart(time, wakeEarliest),
            enabled = true,
            appliesToday = true,
            events = emptyList(),
        )

        assertEquals(Decision.Skip("还没有到起床最早时间"), unlock(midnight + 30 * MINUTE))
        assertEquals(Decision.Skip("还没有到起床最早时间"), unlock(midnight + (wakeEarliest - 1) * MINUTE))
        assertEquals(Decision.Remind("当日首次解锁"), unlock(midnight + wakeEarliest * MINUTE))
    }
}

private const val MINUTE = 60_000L
