package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.EventKind
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.logic.Decision
import dev.karasawaumi.dontforget.logic.JudgmentRules
import dev.karasawaumi.dontforget.logic.PlaceReading
import dev.karasawaumi.dontforget.logic.PlaceRules
import dev.karasawaumi.dontforget.logic.PlaceState
import dev.karasawaumi.dontforget.logic.PlaceTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L

/** 起点判断、位置防抖和出门清单的判断。读数和记录都是构造的。 */
class PlaceRulesTest {

    private val dayStart: Long = 1_700_000_000_000L
    private val debounce = 2 * MINUTE
    private val homeLat = 31.2304
    private val homeLon = 121.4737

    private fun judgment(contextId: String, at: Long) =
        EventRecordEntity(
            at = at,
            kind = EventKind.JUDGMENT,
            contextId = contextId,
            contextTitle = contextId,
            result = JudgmentRules.RESULT_REMINDED,
            reason = "测试",
        )

    // ---------- 起点判断 ----------

    @Test
    fun `启动时手机在家的范围之内，状态是在家`() {
        assertEquals(PlaceState.AT_HOME, PlaceRules.initialState(insideHome = true))
    }

    @Test
    fun `启动时手机在家的范围之外，状态是外出`() {
        assertEquals(PlaceState.OUT, PlaceRules.initialState(insideHome = false))
    }

    @Test
    fun `启动时位置无法确定，状态是位置未知`() {
        assertEquals(PlaceState.UNKNOWN, PlaceRules.initialState(insideHome = null))
    }

    @Test
    fun `启动时位置未知，之后的读数只确定状态，不触发清单`() {
        // 启动时位置未知：读数持续达到位置防抖时长后只确定状态，不触发清单。
        val tracker = PlaceTracker(PlaceState.UNKNOWN)
        assertNull(tracker.onReading(PlaceReading(dayStart, insideHome = true), debounce))
        assertEquals(PlaceState.UNKNOWN, tracker.state)
        val transition = tracker.onReading(PlaceReading(dayStart + debounce, insideHome = true), debounce)

        assertFalse(transition!!.leavesHome)
        assertEquals(PlaceState.AT_HOME, tracker.state)
    }

    @Test
    fun `恢复后不补发：启动时已经在家以外，之后一直在家以外也不提醒出门`() {
        val tracker = PlaceTracker(PlaceRules.initialState(insideHome = false))
        var transition: PlaceTracker.Transition? = null
        for (minutes in 0..10) {
            transition = tracker.onReading(PlaceReading(dayStart + minutes * MINUTE, insideHome = false), debounce)
        }

        assertNull(transition)
        assertEquals(PlaceState.OUT, tracker.state)
    }

    // ---------- 范围 ----------

    @Test
    fun `与家的距离不超过半径时算在家的范围之内`() {
        val inside = PlaceRules.isInside(31.2304, 121.4737, homeLat, homeLon, radiusMeters = 200)
        val edge = PlaceRules.isInside(31.2319, 121.4737, homeLat, homeLon, radiusMeters = 200)
        val outside = PlaceRules.isInside(31.2304, 121.5000, homeLat, homeLon, radiusMeters = 200)

        assertEquals(true, inside)
        assertEquals(true, edge)
        assertEquals(false, outside)
    }

    @Test
    fun `家还没有记录位置时无法判断`() {
        assertNull(PlaceRules.isInside(31.2304, 121.4737, null, null, radiusMeters = 200))
    }

    @Test
    fun `触发原因里的距离取整到十米`() {
        val distance = PlaceRules.distanceMeters(31.2304, 121.4737, 31.2304, 121.5000)

        assertEquals("约 2.5 公里", PlaceRules.distanceText(distance))
        assertEquals("约 210 米", PlaceRules.distanceText(214.0))
    }

    // ---------- 防抖 ----------

    @Test
    fun `在家时离开家的范围并持续达到位置防抖时长，转为外出`() {
        val tracker = PlaceTracker(PlaceState.AT_HOME)
        assertNull(tracker.onReading(PlaceReading(dayStart, insideHome = false), debounce))
        assertEquals(PlaceState.AT_HOME, tracker.state)
        val transition = tracker.onReading(PlaceReading(dayStart + debounce, insideHome = false), debounce)

        assertEquals(PlaceTracker.Transition(dayStart + debounce, PlaceState.AT_HOME, PlaceState.OUT, leavesHome = true), transition)
        assertEquals(PlaceState.OUT, tracker.state)
    }

    @Test
    fun `离开的时间不到位置防抖时长时不发生转移`() {
        val tracker = PlaceTracker(PlaceState.AT_HOME)
        tracker.onReading(PlaceReading(dayStart, insideHome = false), debounce)
        val transition = tracker.onReading(PlaceReading(dayStart + debounce - 1, insideHome = false), debounce)

        assertNull(transition)
        assertEquals(PlaceState.AT_HOME, tracker.state)
    }

    @Test
    fun `在家的范围边缘短暂停留时不误触发：出去后不到防抖时长就回来，计时取消`() {
        val tracker = PlaceTracker(PlaceState.AT_HOME)
        tracker.onReading(PlaceReading(dayStart, insideHome = false), debounce)
        // 回到范围内，计时取消。
        assertNull(tracker.onReading(PlaceReading(dayStart + MINUTE, insideHome = true), debounce))
        assertNull(tracker.pending)
        // 再次出去。计时的起点是这次出去的时刻，不是第一次出去的时刻。
        val transition = tracker.onReading(PlaceReading(dayStart + 2 * MINUTE, insideHome = false), debounce)
        assertNull(transition)
        assertEquals(PlaceState.AT_HOME, tracker.state)
        assertEquals(PlaceTracker.Pending(false, dayStart + 2 * MINUTE), tracker.pending)
    }

    @Test
    fun `反复进出但每次都不足防抖时长时一直不触发`() {
        val tracker = PlaceTracker(PlaceState.AT_HOME)
        // 每 90 秒切换一次内外，持续半小时。
        for (step in 0 until 20) {
            val transition = tracker.onReading(PlaceReading(dayStart + step * 90_000L, insideHome = step % 2 == 1), debounce)
            assertNull("第 $step 次读数不应发生转移", transition)
        }

        assertEquals(PlaceState.AT_HOME, tracker.state)
    }

    @Test
    fun `再次离开家时能够再次转为外出`() {
        val tracker = PlaceTracker(PlaceState.AT_HOME)
        tracker.onReading(PlaceReading(dayStart, insideHome = false), debounce)
        assertTrue(tracker.onReading(PlaceReading(dayStart + debounce, insideHome = false), debounce)!!.leavesHome)
        // 回到家：在家的读数持续达到防抖时长。
        tracker.onReading(PlaceReading(dayStart + 10 * MINUTE, insideHome = true), debounce)
        val home = tracker.onReading(PlaceReading(dayStart + 10 * MINUTE + debounce, insideHome = true), debounce)!!
        assertFalse(home.leavesHome)
        assertEquals(PlaceState.AT_HOME, tracker.state)
        // 再次离开。
        tracker.onReading(PlaceReading(dayStart + 20 * MINUTE, insideHome = false), debounce)
        val again = tracker.onReading(PlaceReading(dayStart + 20 * MINUTE + debounce, insideHome = false), debounce)

        assertTrue(again!!.leavesHome)
        assertEquals(PlaceState.OUT, tracker.state)
    }

    @Test
    fun `位置防抖时长为零时读到范围之外立即转移`() {
        val tracker = PlaceTracker(PlaceState.AT_HOME)
        val transition = tracker.onReading(PlaceReading(dayStart, insideHome = false), debounceMs = 0)

        assertTrue(transition!!.leavesHome)
    }

    // ---------- 出门清单的判断 ----------

    private fun decide(
        now: Long = dayStart + 8 * 60 * MINUTE,
        homeSince: Long? = dayStart,
        enabled: Boolean = true,
        appliesToday: Boolean = true,
        events: List<EventRecordEntity> = emptyList(),
    ): Decision = PlaceRules.decideLeaveHome(now, dayStart, homeSince, enabled, appliesToday, events, PlaceRules.LEAVE_HOME_REASON)

    @Test
    fun `离开家时提醒出门清单，原因是离开家`() {
        assertEquals(Decision.Remind("离开家"), decide())
    }

    @Test
    fun `出门情境关闭或今天不在适用星期内时不提醒`() {
        assertEquals(Decision.Skip("情境已关闭"), decide(enabled = false))
        assertEquals(Decision.Skip("今天不在适用星期内"), decide(appliesToday = false))
    }

    @Test
    fun `出门兜底已经提醒过时，之后真正离开家不再重复提醒`() {
        val events = listOf(judgment(ContextIds.LEAVE_HOME, dayStart + 60 * MINUTE))

        assertEquals(Decision.Skip("这一轮已经提醒过"), decide(now = dayStart + 120 * MINUTE, events = events))
    }

    @Test
    fun `回到家之后再离开，能够再次提醒`() {
        // 上午 8 点出门提醒过，9 点回到家，11 点再次离开。
        val events = listOf(judgment(ContextIds.LEAVE_HOME, dayStart + 8 * 60 * MINUTE))

        assertEquals(Decision.Remind("离开家"), decide(now = dayStart + 11 * 60 * MINUTE, homeSince = dayStart + 9 * 60 * MINUTE, events = events))
    }

    @Test
    fun `兜底提醒之后回过家，再离开时提醒`() {
        val events = listOf(judgment(ContextIds.LEAVE_HOME, dayStart + 60 * MINUTE))

        assertEquals(Decision.Remind("离开家"), decide(homeSince = dayStart + 2 * 60 * MINUTE, events = events))
    }

    @Test
    fun `昨天的出门提醒或其他情境的提醒不影响今天`() {
        val events = listOf(
            judgment(ContextIds.LEAVE_HOME, dayStart - MINUTE),
            judgment(ContextIds.WAKE, dayStart + MINUTE),
        )

        assertEquals(Decision.Remind("离开家"), decide(events = events))
    }

    @Test
    fun `没有记录过回家的时间时按当天计算`() {
        val events = listOf(judgment(ContextIds.LEAVE_HOME, dayStart + 60 * MINUTE))

        assertEquals(Decision.Skip("这一轮已经提醒过"), decide(homeSince = null, events = events))
    }

    @Test
    fun `一轮的起点取当天 0 点和最近一次回家时刻中较晚的一个`() {
        assertEquals(dayStart, PlaceRules.leaveHomeRoundStart(dayStart, homeSince = null))
        assertEquals(dayStart, PlaceRules.leaveHomeRoundStart(dayStart, homeSince = dayStart - MINUTE))
        assertEquals(dayStart + 9 * 60 * MINUTE, PlaceRules.leaveHomeRoundStart(dayStart, homeSince = dayStart + 9 * 60 * MINUTE))
    }
}
