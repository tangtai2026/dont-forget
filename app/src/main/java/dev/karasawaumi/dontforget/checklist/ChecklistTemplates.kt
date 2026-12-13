package dev.karasawaumi.dontforget.checklist

/** 八个情境的编号，数据库和设置都用它们标识情境。 */
object ContextIds {
    const val WAKE = "wake"
    const val LEAVE_HOME = "leave_home"
    const val ARRIVE_OFFICE = "arrive_office"
    const val LEAVE_OFFICE = "leave_office"
    const val ARRIVE_HOME = "arrive_home"
    const val BEDTIME = "bedtime"
    const val TRIP = "trip"
    const val DESTINATION = "destination"
}

/** 一个情境的默认清单模板。 */
data class ChecklistTemplate(
    val contextId: String,
    val title: String,
    val items: List<String>,
)

/** 八个情境的默认清单，内容与规格文档第 6.2 节一致。 */
val builtInChecklists = listOf(
    ChecklistTemplate(ContextIds.WAKE, "起床", listOf("衣物", "今日日程")),
    ChecklistTemplate(ContextIds.LEAVE_HOME, "出门", listOf("钥匙", "钱包", "手机", "门锁")),
    ChecklistTemplate(ContextIds.ARRIVE_OFFICE, "到公司", listOf("工牌", "打卡", "今日任务")),
    // 规格文档第 6.5 节：未完成事项由其他清单里标记的事项动态生成，不再是清单里的固定一项。
    ChecklistTemplate(ContextIds.LEAVE_OFFICE, "下班", listOf("电脑", "文件")),
    ChecklistTemplate(ContextIds.ARRIVE_HOME, "回家", listOf("买菜", "取快递", "缴费")),
    ChecklistTemplate(ContextIds.BEDTIME, "睡前", listOf("门锁", "闹钟", "充电")),
    ChecklistTemplate(ContextIds.TRIP, "出远门", listOf("证件", "机票", "药品", "行李")),
    ChecklistTemplate(ContextIds.DESTINATION, "到达目的地", listOf("预约", "取票", "签到")),
)

/** 八个内置情境的编号。其余编号的情境都是用户新建的。 */
val builtInContextIds: Set<String> = builtInChecklists.map { it.contextId }.toSet()
