package dev.karasawaumi.dontforget.delivery

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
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
import dev.karasawaumi.dontforget.logic.QuietRunRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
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
     *
     * 规格文档第 5.2 节：通知在判断记录写入之后，按延迟投递的规则决定何时发出。
     * 用户在设置页手动测试时立即发出，因为这时用户正看着屏幕等这条通知。
     */
    fun remind(contextId: String, title: String, reason: String, delay: Boolean = true) {
        scope.launch {
            // 规格文档第 8.2 节：静默运行期间只记录判断，所有通知都不发出。判断记录已经由调用方写入。
            if (QuietRunRules.suppressesNotifications((database.settingsDao().getSettings() ?: SettingsEntity()).quietRun)) {
                return@launch
            }
            val now = System.currentTimeMillis()
            // 规格文档第 3.4 节：行程情境与日常情境同时发生时合并为一份清单，只保留原来那一条通知。
            val partnerIds = if (contextId == ContextIds.TRIP) dailyContextIds else listOf(ContextIds.TRIP)
            val partner = dao.latestUnhandled(partnerIds)
            val recordId: Long
            val shownContextId: String
            val shownTitle: String
            val shownReason: String
            if (isMergeable(partner, now) && contextId !in partner!!.contextIds()) {
                val ids = partner.contextIds() + contextId
                shownTitle = (listOf(partner.contextTitle) + title).distinct().joinToString("、")
                shownReason = partner.reason + "；" + reason
                dao.merge(partner.id, ids.joinToString(","), shownTitle, shownReason)
                recordId = partner.id
                shownContextId = partner.contextId
            } else {
                recordId = dao.insert(
                    ReminderRecordEntity(
                        contextId = contextId,
                        contextTitle = title,
                        reason = reason,
                        triggeredAt = now,
                    ),
                )
                shownContextId = contextId
                shownTitle = title
                shownReason = reason
            }
            // 延迟期间这一轮已经记入提醒记录，但还没有处理，不会被当作“已处理”。
            if (delay) awaitDelivery(now)
            AppNotifications.show(context, recordId, shownContextId, shownTitle, shownReason, isNight(System.currentTimeMillis()))
        }
    }

    /** 规格文档第 5.2 节：开启了延迟投递，并且用户正在使用手机时，等到熄屏或锁屏后再发出，最多推迟 3 分钟。 */
    private suspend fun awaitDelivery(decidedAt: Long) {
        val delayed = database.settingsDao().getSettings()?.delayedDelivery ?: true
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        DeliveryTiming.awaitDelivery(
            delayedDelivery = delayed,
            decidedAt = decidedAt,
            now = { System.currentTimeMillis() },
            userActive = { DeliveryTiming.isInUse(power.isInteractive, keyguard.isKeyguardLocked) },
            sleep = { delay(it) },
        )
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
