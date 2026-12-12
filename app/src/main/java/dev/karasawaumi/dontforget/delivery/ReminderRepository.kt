package dev.karasawaumi.dontforget.delivery

import android.content.Context
import dev.karasawaumi.dontforget.data.AppDatabase
import dev.karasawaumi.dontforget.data.Handling
import dev.karasawaumi.dontforget.data.ReminderRecordEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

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
            val recordId = dao.insert(
                ReminderRecordEntity(
                    contextId = contextId,
                    contextTitle = title,
                    reason = reason,
                    triggeredAt = System.currentTimeMillis(),
                ),
            )
            AppNotifications.show(context, recordId, contextId, title, reason)
        }
    }

    /** 结束一轮提醒：记录处理方式，然后执行 onDone。 */
    fun handle(recordId: Long, handling: Handling, onDone: () -> Unit = {}) {
        scope.launch {
            dao.handle(recordId, handling, System.currentTimeMillis())
            onDone()
        }
    }
}
