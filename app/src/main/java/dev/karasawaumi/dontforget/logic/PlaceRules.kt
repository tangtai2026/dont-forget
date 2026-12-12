package dev.karasawaumi.dontforget.logic

import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.data.EventRecordEntity
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 与家和公司的位置相比，手机现在所处的状态（规格文档第 3.1 节）。“睡眠中”由后续的票加入。 */
enum class PlaceState(val label: String) {
    /** 无法确定位置。这时不触发任何清单，等待下一次转移。 */
    UNKNOWN("位置未知"),
    AT_HOME("在家"),
    OUT("外出"),
    AT_OFFICE("在公司"),
}

/**
 * 一次位置读数：at 时刻手机是否位于家、公司的范围之内。
 * 公司还没有记录位置时，insideOffice 为 false。
 */
data class PlaceReading(val at: Long, val insideHome: Boolean, val insideOffice: Boolean = false)

object PlaceRules {

    /** 出门清单的触发原因，写进判断记录和通知。 */
    const val LEAVE_HOME_REASON = "离开家"

    /**
     * 起点判断（规格文档第 3.3 节第 1 条）：应用启动或手机重启后，根据当前位置确定状态。
     * 只确定状态，不触发任何清单。家的范围和公司的范围重叠时算在家。
     *
     * @param insideHome 当前位置在家的范围之内时为 true，之外为 false，无法确定时为 null
     * @param insideOffice 当前位置在公司的范围之内时为 true，之外或公司没有记录位置时为 false
     */
    fun initialState(insideHome: Boolean?, insideOffice: Boolean? = null): PlaceState = when {
        insideHome == null -> PlaceState.UNKNOWN
        insideHome -> PlaceState.AT_HOME
        insideOffice == true -> PlaceState.AT_OFFICE
        else -> PlaceState.OUT
    }

    /** 读数所说的位置对应的状态。 */
    internal fun stateOf(reading: PlaceReading): PlaceState = when {
        reading.insideHome -> PlaceState.AT_HOME
        reading.insideOffice -> PlaceState.AT_OFFICE
        else -> PlaceState.OUT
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

    /** 到公司清单的触发原因，写进判断记录和通知。 */
    const val ARRIVE_OFFICE_REASON = "到公司"

    /**
     * 到公司的判断（规格文档第 3.2 节的 T3、第 3.3 节第 5 条）。没有兜底，也不受时间限制。
     * 只依赖传入的记录，可以用构造的记录来测试。
     *
     * @param outSince 这一轮外出的起点，即最近一次状态变为“外出”的时刻。没有记录时为 null
     * @param events 这一段时间内的全部记录
     */
    fun decideArriveOffice(
        now: Long,
        outSince: Long?,
        enabled: Boolean,
        appliesToday: Boolean,
        events: List<EventRecordEntity>,
        reason: String,
    ): Decision {
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesToday) return Decision.Skip("今天不在适用星期内")
        if (JudgmentRules.hasRemindedSince(events, ContextIds.ARRIVE_OFFICE, outSince ?: Long.MIN_VALUE, now)) {
            return Decision.Skip("这一轮已经提醒过")
        }
        return Decision.Remind(reason)
    }

    /** 下班清单的触发原因，写进判断记录和通知。 */
    const val LEAVE_OFFICE_REASON = "下班"

    /** 午休时段内离开公司时不提醒的原因（规格文档第 3.3 节第 6 条）。 */
    const val IN_LUNCH = "午休时段内"

    /**
     * 当前时刻是否在午休时段内。start 和 end 是从 0 点起的分钟数，时段包含起点、不包含终点。
     * 只依赖传入的数值，可以用构造的数值来测试。
     */
    fun isLunchTime(minuteOfDay: Int, start: Int, end: Int): Boolean = minuteOfDay in start until end

    /**
     * 下班的判断（规格文档第 3.2 节的 T4、第 3.3 节第 5、6 条、第 5.4 节）。
     * 午休时段内离开公司不提醒；下班兜底提醒过之后，当天真正离开公司时不再重复提醒。
     * 只依赖传入的记录，可以用构造的记录来测试。
     *
     * @param dayStart 当天 0 点的时间
     * @param inLunch 当前是否在午休时段内
     * @param events dayStart 之后的全部记录
     */
    fun decideLeaveOffice(
        now: Long,
        dayStart: Long,
        inLunch: Boolean,
        enabled: Boolean,
        appliesToday: Boolean,
        events: List<EventRecordEntity>,
        reason: String,
    ): Decision {
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesToday) return Decision.Skip("今天不在适用星期内")
        if (inLunch) return Decision.Skip(IN_LUNCH)
        if (JudgmentRules.hasRemindedSince(events, ContextIds.LEAVE_OFFICE, dayStart, now)) {
            return Decision.Skip("今天已经提醒过")
        }
        return Decision.Remind(reason)
    }

    /** 下班兜底不提醒的原因：到下班兜底时间时手机已经不在公司。 */
    const val NOT_AT_OFFICE = "不在公司"

    /**
     * 下班兜底的判断（规格文档第 5.4 节）：到下班兜底时间时仍在公司，并且当天没有提醒过下班清单，才提醒一次。
     * 只依赖传入的记录，可以用构造的记录来测试。
     *
     * @param atOffice 到下班兜底时间时手机是否处于“在公司”状态
     * @param dayStart 当天 0 点的时间
     * @param events dayStart 之后的全部记录
     */
    fun decideLeaveOfficeFallback(
        now: Long,
        dayStart: Long,
        atOffice: Boolean,
        enabled: Boolean,
        appliesToday: Boolean,
        events: List<EventRecordEntity>,
        reason: String,
    ): Decision {
        if (!atOffice) return Decision.Skip(NOT_AT_OFFICE)
        if (!enabled) return Decision.Skip("情境已关闭")
        if (!appliesToday) return Decision.Skip("今天不在适用星期内")
        if (JudgmentRules.hasRemindedSince(events, ContextIds.LEAVE_OFFICE, dayStart, now)) {
            return Decision.Skip("今天已经提醒过")
        }
        return Decision.Remind(reason)
    }

    /**
     * 睡前情境要求手机在家（规格文档第 3.2 节的 T6）。
     * 位置未知时不因此拦住提醒；在公司和外出都不算在家。
     *
     * @param lastStateLabel 最近一次位置状态记录的状态，没有记录时为 null
     */
    fun isHomeForBedtime(lastStateLabel: String?): Boolean =
        lastStateLabel != PlaceState.OUT.label && lastStateLabel != PlaceState.AT_OFFICE.label

    private const val EARTH_RADIUS_METERS = 6_371_000.0
}

/** 触发原因里关于 WiFi 的部分。 */
object WifiRules {
    /** 断开家里 WiFi 后视为离开家（规格文档第 4.1 节）。[seconds] 是 WiFi 防抖时长。 */
    fun leaveHomeReason(seconds: Int): String = "断开家里 WiFi，并持续了 $seconds 秒"

    /** 连上家里 WiFi 时回家清单的触发原因。[minutes] 是回家清单等待时长。 */
    fun arriveHomeReason(minutes: Int): String = PlaceRules.ARRIVE_HOME_REASON + "，连上家里 WiFi，并在家持续了 $minutes 分钟"

    /** 连上公司 WiFi 时到公司清单的触发原因。 */
    const val ARRIVE_OFFICE_REASON: String = PlaceRules.ARRIVE_OFFICE_REASON + "，连上公司 WiFi"

    /**
     * 把位置读数和 WiFi 的连接状态合在一起（规格文档第 4.1 节）：位置在范围之内，或者连着对应的 WiFi，都算在范围之内。
     * 只依赖传入的数据，可以用构造的读数来测试。
     */
    fun combine(location: PlaceReading, wifiHome: Boolean, wifiOffice: Boolean): PlaceReading =
        location.copy(insideHome = location.insideHome || wifiHome, insideOffice = location.insideOffice || wifiOffice)

    /**
     * WiFi 连接状态的防抖（规格文档第 4.2 节）：状态与已确认的不同时开始计时，持续达到 WiFi 防抖时长才确认。
     * 确认之后调用方再送出读数，所以之后不需要再等位置的防抖时长。
     * 只依赖传入的状态和时刻，可以用构造的数据来测试。
     */
    class Tracker(private val debounceMs: Long, initialHome: Boolean = false, initialOffice: Boolean = false) {
        /** 正在计时中的状态：从 since 起一直没有再变化。 */
        data class Pending(val home: Boolean, val office: Boolean, val since: Long)

        /** 已确认的状态：是否连着家里的 WiFi、公司的 WiFi。 */
        var connectedHome = initialHome
            private set

        var connectedOffice = initialOffice
            private set

        var pending: Pending? = null
            private set

        /**
         * 处理一次当前的连接状态。状态变化并持续达到防抖时长后确认，这时返回 true；其余情况返回 false。
         * 调用方在计时期间要隔一段时间再调用一次。
         */
        fun onState(home: Boolean, office: Boolean, at: Long): Boolean {
            // 回到已经确认的状态，计时取消。
            if (home == connectedHome && office == connectedOffice) {
                pending = null
                return false
            }
            val current = pending
            if (current == null || current.home != home || current.office != office) {
                pending = Pending(home, office, at)
                if (debounceMs > 0) return false
            }
            val since = pending!!.since
            if (at - since < debounceMs) return false
            pending = null
            connectedHome = home
            connectedOffice = office
            return true
        }
    }
}

/**
 * 位置读数的防抖（规格文档第 4.2 节）：读数与当前状态不一致时开始计时，
 * 持续达到位置防抖时长才发生转移；期间读数恢复一致就取消计时。
 * 从外出回到家的范围之内时要持续得更久：达到回家清单等待时长才转为“在家”（规格文档第 3.3 节第 7 条）。
 * 只依赖传入的读数，可以用构造的读数来测试。
 */
class PlaceTracker(startState: PlaceState) {

    /** 正在计时中的不一致读数：从 since 起手机一直位于 insideHome、insideOffice 所说的位置。 */
    data class Pending(val insideHome: Boolean, val since: Long, val insideOffice: Boolean = false)

    /**
     * 一次发生的转移。leavesHome 为 true 表示是离开了家，需要判断出门清单；
     * arrivesHome 为 true 表示是回到家，需要判断回家清单；
     * arrivesOffice 为 true 表示是到了公司，需要判断到公司清单；
     * leavesOffice 为 true 表示是离开了公司，需要判断下班清单。
     * 从位置未知确定状态不算发生转移，四个标记都是 false。
     */
    data class Transition(
        val at: Long,
        val from: PlaceState,
        val to: PlaceState,
        val leavesHome: Boolean,
        val arrivesHome: Boolean = false,
        val arrivesOffice: Boolean = false,
        val leavesOffice: Boolean = false,
        /** 这次转移是根据哪种信号的读数确认的，决定触发原因的写法。 */
        val source: Source = Source.LOCATION,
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
     * @param debounceMs 这次读数需要持续的时间。WiFi 的读数在防抖用完后才送进来，传 0
     * @param source 这次读数来自哪种信号。计时以开始计时的那一次读数为准
     */
    fun onReading(
        reading: PlaceReading,
        debounceMs: Long,
        arriveWaitMs: Long = debounceMs,
        source: Source = Source.LOCATION,
    ): Transition? {
        val to = PlaceRules.stateOf(reading)
        // 位置未知时任何读数都与状态不一致，稳定之后直接确定状态，不触发清单。
        if (state != PlaceState.UNKNOWN && state == to) {
            pending = null
            return null
        }
        val holdMs = if (reading.insideHome) PlaceRules.arriveWaitMs(debounceMs, arriveWaitMs) else debounceMs
        val current = pending
        if (current == null || current.insideHome != reading.insideHome || current.insideOffice != reading.insideOffice) {
            pending = Pending(reading.insideHome, reading.at, reading.insideOffice)
            pendingHoldMs = holdMs
            pendingSource = source
            // 时长为零时不需要等之后的读数。
            if (holdMs > 0) return null
        }
        // 读数的时刻必须达到计时起点加需要持续的时长，只有经过的时间不够。
        if (reading.at - pending!!.since < pendingHoldMs) return null
        pending = null
        val from = state
        state = to
        // 从位置未知确定状态不算发生转移，不触发任何清单。
        val known = from != PlaceState.UNKNOWN
        return Transition(
            reading.at,
            from,
            to,
            leavesHome = known && from == PlaceState.AT_HOME,
            arrivesHome = known && to == PlaceState.AT_HOME,
            arrivesOffice = known && to == PlaceState.AT_OFFICE,
            leavesOffice = known && from == PlaceState.AT_OFFICE,
            source = pendingSource,
        )
    }

    /** 读数来自哪种信号。WiFi 的读数在 WiFi 防抖用完之后才送进来，不再需要等待位置的防抖时长。 */
    enum class Source { LOCATION, WIFI }

    /** 正在计时中的读数需要持续的时长和来源。同一种读数之后再次到达时不改变它们。 */
    private var pendingHoldMs = 0L
    private var pendingSource: Source = Source.LOCATION
}
