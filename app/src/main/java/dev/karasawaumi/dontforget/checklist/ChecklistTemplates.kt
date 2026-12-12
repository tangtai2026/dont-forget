package dev.karasawaumi.dontforget.checklist

/** 一个情境的默认清单模板。 */
data class ChecklistTemplate(
    val contextId: String,
    val title: String,
    val items: List<String>,
)

/** 八个情境的默认清单，内容与规格文档第 6.2 节一致。 */
val builtInChecklists = listOf(
    ChecklistTemplate("wake", "起床", listOf("衣物", "今日日程")),
    ChecklistTemplate("leave_home", "出门", listOf("钥匙", "钱包", "手机", "门锁")),
    ChecklistTemplate("arrive_office", "到公司", listOf("工牌", "打卡", "今日任务")),
    ChecklistTemplate("leave_office", "下班", listOf("电脑", "文件", "未完成事项")),
    ChecklistTemplate("arrive_home", "回家", listOf("买菜", "取快递", "缴费")),
    ChecklistTemplate("bedtime", "睡前", listOf("门锁", "闹钟", "充电")),
    ChecklistTemplate("trip", "出远门", listOf("证件", "机票", "药品", "行李")),
    ChecklistTemplate("destination", "到达目的地", listOf("预约", "取票", "签到")),
)
