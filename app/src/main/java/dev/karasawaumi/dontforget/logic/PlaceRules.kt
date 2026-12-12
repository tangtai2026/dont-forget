package dev.karasawaumi.dontforget.logic

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.EventRecordEntity
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 与家的位置相比，手机现在所处的状态（规格文档第 3.1 节）。“在公司”和“睡眠中”由后续的票加入。 */
enum class PlaceState(val label: String) {
    /** 无法确定位置。这时不触发任何清单，等待下一次转移。 */
    UNKNOWN("位置未知"),
    AT_HOME("在家"),
    OUT("外出"),
}

/** 一次位置读数：at 时刻手机是否位于家的范围之内。 */
data class PlaceReading(val at: Long, val insideHome: Boolean)

object PlaceRules {

    /** 出门清单的触发原因，写进判断记录和通知。 */
    const val LEAVE_HOME_REASON = "离开家"

    /**
     * 起点判断（规格文档第 3.3 节第 1 条）：应用启动或手机重启后，根据当前位置确定状态。
     * 只确定状态，不触发任何清单。
     *
     * @param insideHome 当前位置在家的范围之内时为 true，之外为 false，无法确定时为 null
     */
    fun initialState(insideHome: Boolean?): PlaceState = when (insideHome) {
        true -> PlaceState.AT_HOME
        false -> PlaceState.OUT
        null -> PlaceState.UNKNOWN
    }

    /** 地球上两点的距离，单位是米。 */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * 一个位置是否在一个地点的范围之内。
     *
     * @return 在范围之内为 true，之外为 false；地点还没有记录位置时无法判断，返回 null
     */
    fun isInside(lat: Double?, lon: Double?, placeLat: Double?, placeLon: Double?, radiusMeters: Int): Boolean? {
        if (lat == null || lon == null || placeLat == null || placeLon == null) return null
        return distanceMeters(lat, lon, placeLat, placeLon) <= radiusMeters
    }

    /** 离开家多远，写进触发原因。取整到十米。 */
    fun distanceText(meters: Double): String {
        val rounded = (meters / 10).roundToInt() * 10
        return if (rounded >= 1000) {
            "约 ${"%.1f".format(rounded / 1000.0)} 公里"
        } else {
            "约 $rounded 米"
        }
    }

    /**
     * 出门清单一轮的起点：当天 0 点和最近一次状态变为“在家”的时刻中较晚的一个。
     * 不晚于它的提醒不属于这一轮。
     */
    fun leaveHomeRoundStart(dayStart: Long, homeSince: Long?): Long =
        if (homeSince != null && homeSince > dayStart) homeSince else dayStart

    /**
     * 出门清单的判断（规格文档第 3.2 节的 T2、第 5.4 节、第 7.1 节）。
     * 一轮从状态变为“在家”开始：这一轮里已经提醒过（包括出门兜底的提醒）就不再重复提醒；
     * 回到家之后再离开是新的一轮，会再次提醒。
     * 只依赖传入的记录，可以用构造的记录来测试。
     *
     * @param dayStart 当天 0 点的时间
     * @param homeSince 这一轮开始的时间，即最近一次状态变为“在家”的时刻。没有记录时为 null
     * @param events dayStart 之后的全部记录
     */
    fun decideLeaveHome(
        now: Long,
        dayStart: Long,
        homeSince: Long?,
        enabled: Boolean,
        appliesToday: Boolean,
        events: List<EventRecordEntity>,
        reason: String,
    ): Decision {
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesToday) return Decision.Skip("今天不在适用星期内")
        val roundStart = leaveHomeRoundStart(dayStart, homeSince)
        if (JudgmentRules.hasRemindedSince(events, ContextIds.LEAVE_HOME, roundStart, now)) return Decision.Skip("这一轮已经提醒过")
        return Decision.Remind(reason)
    }

    /** 回家清单的触发原因，写进判断记录和通知。 */
    const val ARRIVE_HOME_REASON = "到家"

    /**
     * 回家清单的判断（规格文档第 3.2 节的 T5、第 3.3 节第 7 条、第 5.4 节）。
     * 回家清单不受时间限制，只看情境是否开启、今天是否适用，以及这一轮外出是否已经提醒过。
     * 只依赖传入的记录，可以用构造的记录来测试。
     *
     * @param outSince 这一轮的起点，即最近一次状态变为“外出”的时刻。没有记录时为 null
     * @param events 这一段时间内的全部记录
     */
    fun decideArriveHome(
        now: Long,
        outSince: Long?,
        enabled: Boolean,
        appliesToday: Boolean,
        events: List<EventRecordEntity>,
        reason: String,
    ): Decision {
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesToday) return Decision.Skip("今天不在适用星期内")
        if (JudgmentRules.hasRemindedSince(events, ContextIds.ARRIVE_HOME, outSince ?: Long.MIN_VALUE, now)) {
            return Decision.Skip("这一轮已经提醒过")
        }
        return Decision.Remind(reason)
    }

    /**
     * 回家判断需要手机持续位于家的范围之内的时长（规格文档第 3.3 节第 7 条）：
     * 回家清单等待时长，并且不短于位置防抖时长。
     */
    fun arriveWaitMs(debounceMs: Long, homeWaitMs: Long): Long = maxOf(debounceMs, homeWaitMs)

    private const val EARTH_RADIUS_METERS = 6_371_000.0
}

/**
 * 位置读数的防抖（规格文档第 4.2 节）：读数与当前状态不一致时开始计时，
 * 持续达到位置防抖时长才发生转移；期间读数恢复一致就取消计时。
 * 从外出回到家的范围之内时要持续得更久：达到回家清单等待时长才转为“在家”（规格文档第 3.3 节第 7 条）。
 * 只依赖传入的读数，可以用构造的读数来测试。
 */
class PlaceTracker(startState: PlaceState) {

    /** 正在计时中的不一致读数：从 since 起手机一直位于 insideHome 所说的一侧。 */
    data class Pending(val insideHome: Boolean, val since: Long)

    /**
     * 一次发生的转移。leavesHome 为 true 表示是从在家变为外出，需要判断出门清单；
     * arrivesHome 为 true 表示是从外出变为在家，需要判断回家清单。
     */
    data class Transition(
        val at: Long,
        val from: PlaceState,
        val to: PlaceState,
        val leavesHome: Boolean,
        val arrivesHome: Boolean = false,
    )

    var state: PlaceState = startState
        private set

    var pending: Pending? = null
        private set

    /**
     * 处理一次读数。没有发生转移时返回 null。
     *
     * @param debounceMs 位置防抖时长
     * @param arriveWaitMs 回家清单等待时长。读数位于家的范围之内时，要持续达到它与位置防抖时长中较长的一个才转移
     */
    fun onReading(reading: PlaceReading, debounceMs: Long, arriveWaitMs: Long = debounceMs): Transition? {
        if (agreesWith(state, reading.insideHome)) {
            pending = null
            return null
        }
        val holdMs = if (reading.insideHome) PlaceRules.arriveWaitMs(debounceMs, arriveWaitMs) else debounceMs
        val current = pending
        if (current == null || current.insideHome != reading.insideHome) {
            pending = Pending(reading.insideHome, reading.at)
            // 时长为零时不需要等之后的读数。
            if (holdMs > 0) return null
        }
        // 读数的时刻必须达到计时起点加需要持续的时长，只有经过的时间不够。
        if (reading.at - pending!!.since < holdMs) return null
        pending = null
        val from = state
        val to = if (reading.insideHome) PlaceState.AT_HOME else PlaceState.OUT
        state = to
        return Transition(
            reading.at,
            from,
            to,
            leavesHome = from == PlaceState.AT_HOME && to == PlaceState.OUT,
            arrivesHome = from == PlaceState.OUT && to == PlaceState.AT_HOME,
        )
    }

    private fun agreesWith(state: PlaceState, insideHome: Boolean): Boolean = when (state) {
        PlaceState.AT_HOME -> insideHome
        // 位置未知时任何读数都与状态不一致，稳定之后直接确定状态，不触发清单。
        PlaceState.OUT, PlaceState.UNKNOWN -> !insideHome && state == PlaceState.OUT
    }
}
