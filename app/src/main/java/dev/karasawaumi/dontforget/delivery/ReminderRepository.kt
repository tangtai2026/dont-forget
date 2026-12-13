package dev.karasawaumi.dontforget.delivery

import android.content.Context
import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.checklist.builtInContextIds
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.Handling
import dev.karasawaumi.dontforget.data.ReminderRecordEntity
import dev.karasawaumi.dontforget.data.SettingsEntity
import dev.karasawaumi.dontforget.logic.JudgmentRules
import dev.karasawaumi.dontforget.logic.contextIds
import dev.karasawaumi.dontforget.logic.isMergeable
import dev.karasawaumi.dontforget.logic.nightStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** 可以与行程情境合并的日常情境。“到达目的地”只能手动打开，不参与合并。 */
private val dailyContextIds = builtInContextIds.filter { it != ContextIds.TRIP && it != ContextIds.DESTINATION }

/** 提醒的发出、处理和提醒记录。 */
class ReminderRepository(
    private val database: AppDatabase,
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val dao = database.reminderRecordDao()

    /** 一个情境最近的一轮提醒。它已经处理、并且之后没有新的提醒时，清单页显示“本轮已处理”。 */
    fun observeLatestRound(contextId: String): Flow<ReminderRecordEntity?> = dao.observeLatest(contextId)

    /**
     * 对一个情境发出一轮提醒：先写入提醒记录，再发出通知。
     * 每次调用都是新的一轮，上一轮即使没有处理也结束。
     */
    fun remind(contextId: String, title: String, reason: String) {
        scope.launch {
            val now = System.currentTimeMillis()
            val night = isNight(now)
            // 规格文档第 3.4 节：行程情境与日常情境同时发生时合并为一份清单，只保留原来那一条通知。
            val partnerIds = if (contextId == ContextIds.TRIP) dailyContextIds else listOf(ContextIds.TRIP)
            val partner = dao.latestUnhandled(partnerIds)
            if (isMergeable(partner, now) && contextId !in partner!!.contextIds()) {
                val ids = partner.contextIds() + contextId
                val mergedTitle = (listOf(partner.contextTitle) + title).distinct().joinToString("、")
                val mergedReason = partner.reason + "；" + reason
                dao.merge(partner.id, ids.joinToString(","), mergedTitle, mergedReason)
                AppNotifications.show(context, partner.id, partner.contextId, mergedTitle, mergedReason, night)
                return@launch
            }
            val recordId = dao.insert(
                ReminderRecordEntity(
                    contextId = contextId,
                    contextTitle = title,
                    reason = reason,
                    triggeredAt = now,
                ),
            )
            AppNotifications.show(context, recordId, contextId, title, reason, night)
        }
    }

    /** 夜间时段内的所有通知都用夜间渠道，只震动不响铃（规格文档第 7.3 节）。 */
    private suspend fun isNight(now: Long): Boolean {
        val settings = database.settingsDao().getSettings() ?: SettingsEntity()
        val start = nightStart(now, settings.bedtimePrepMinutes)
        return JudgmentRules.isNight(
            now = now,
            nightStart = start,
            wakeEarliestMinutes = settings.wakeEarliestMinutes,
            events = database.eventRecordDao().since(start),
        )
    }

    /** 结束一轮提醒：记录处理方式，然后执行 onDone。 */
    fun handle(recordId: Long, handling: Handling, onDone: () -> Unit = {}) {
        scope.launch {
            dao.handle(recordId, handling, System.currentTimeMillis())
            onDone()
        }
    }
}
