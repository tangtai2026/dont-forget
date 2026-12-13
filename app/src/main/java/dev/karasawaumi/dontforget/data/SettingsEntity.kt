package dev.karasawaumi.dontforget.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.karasawaumi.dontforget.logic.DEFAULT_TRIP_KEYWORDS

/**
 * 全部通用设置，保存在 id 为 1 的一行里。
 * 一天中的时刻用“从 0 点起的分钟数”表示，时长按字段名注明的单位保存。
 * 各字段的默认值与规格文档第 10 节一致。
 */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    /** 起床最早时间，默认 06:00。 */
    val wakeEarliestMinutes: Int = 6 * 60,
    /** 下班兜底时间，默认 19:00。 */
    val leaveOfficeFallbackMinutes: Int = 19 * 60,
    /** 出门兜底，默认关闭。 */
    val leaveHomeFallbackEnabled: Boolean = false,
    /** 出门兜底时间。规格文档没有规定默认值，这里取 08:00。 */
    val leaveHomeFallbackMinutes: Int = 8 * 60,
    /** 准备睡觉时间，默认 22:30。 */
    val bedtimePrepMinutes: Int = 22 * 60 + 30,
    /** 入睡截止时间，默认 23:30，可以单独修改。 */
    val sleepDeadlineMinutes: Int = 23 * 60 + 30,
    /** 午休时段，默认 12:00 到 14:00。 */
    val lunchStartMinutes: Int = 12 * 60,
    val lunchEndMinutes: Int = 14 * 60,
    /** 回家清单等待时长，默认 10 分钟。 */
    val homeArrivalWaitMinutes: Int = 10,
    /** 位置防抖时长，默认 2 分钟。 */
    val locationDebounceMinutes: Int = 2,
    /** WiFi 防抖时长，默认 30 秒。 */
    val wifiDebounceSeconds: Int = 30,
    /** 静置防抖时长，默认 5 分钟。 */
    val stillnessDebounceMinutes: Int = 5,
    /** 延迟投递，默认开启。 */
    val delayedDelivery: Boolean = true,
    /** 静默运行：只记录判断，不发送通知。新安装后开启（规格文档第 8 节）；升级上来的安装默认关闭。 */
    val quietRun: Boolean = true,
    /** 这一次静默运行的开始时刻。0 表示还没有开始，应用启动时写入当前时间。 */
    val quietRunStartAt: Long = 0,
    /** 行程关键词，日程标题包含其中任何一个时视为行程事件（规格文档第 3.4 节）。 */
    val tripKeywords: String = DEFAULT_TRIP_KEYWORDS,
)
