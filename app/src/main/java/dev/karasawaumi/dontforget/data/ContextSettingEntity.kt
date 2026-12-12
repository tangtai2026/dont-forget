package dev.karasawaumi.dontforget.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.karasawaumi.dontforget.checklist.ContextIds

/**
 * 一个情境的开关和适用星期。
 */
@Entity(tableName = "context_setting")
data class ContextSettingEntity(
    @PrimaryKey val contextId: String,
    /**
     * 适用星期，用一个整数的七个二进制位表示：
     * 从最低位起依次是周一到周日，该位为 1 表示这一天适用。
     */
    val weekDays: Int,
    /** 情境开关，关闭后该情境不触发。 */
    val enabled: Boolean = true,
) {
    companion object {
        /** 每一天都适用。 */
        const val EVERY_DAY = 0b1111111

        /** 只在周一到周五适用。 */
        const val MONDAY_TO_FRIDAY = 0b0011111

        /** 规格文档第 3.3 节第 5 条：到公司和下班默认只在周一到周五，其余每天都触发。 */
        fun defaultWeekDays(contextId: String): Int =
            if (contextId == ContextIds.ARRIVE_OFFICE || contextId == ContextIds.LEAVE_OFFICE) {
                MONDAY_TO_FRIDAY
            } else {
                EVERY_DAY
            }
    }
}

/** 星期几的编号与 weekDays 的二进制位对应：周一为 0，周日为 6。 */
fun ContextSettingEntity.appliesOn(dayIndex: Int): Boolean = (weekDays shr dayIndex) and 1 == 1

/** 返回把 dayIndex 这一天设为 enabled 之后的新设置。 */
fun ContextSettingEntity.withDay(dayIndex: Int, enabled: Boolean): ContextSettingEntity {
    val bit = 1 shl dayIndex
    return copy(weekDays = if (enabled) weekDays or bit else weekDays and bit.inv())
}
