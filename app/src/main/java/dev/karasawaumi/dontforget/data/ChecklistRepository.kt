package dev.karasawaumi.dontforget.data

import androidx.room.withTransaction
import dev.karasawaumi.dontforget.checklist.builtInChecklists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.UUID

/** 情境和清单的读取、编辑、删除和初始化。 */
class ChecklistRepository(
    private val database: AppDatabase,
    private val scope: CoroutineScope,
) {
    private val dao = database.checklistItemDao()
    private val contextDao = database.contextDao()

    fun observeContexts(): Flow<List<ContextEntity>> = contextDao.observeAll()

    fun observeItems(contextId: String): Flow<List<ChecklistItemEntity>> =
        dao.observeByContext(contextId)

    fun observeUnfinished(): Flow<List<ChecklistItemEntity>> = dao.observeUnfinished()

    fun toggle(item: ChecklistItemEntity) {
        scope.launch { dao.update(item.copy(checked = !item.checked)) }
    }

    /** 把一项标记为未完成事项，或者取消标记。 */
    fun markUnfinished(item: ChecklistItemEntity, unfinished: Boolean = true) {
        scope.launch { dao.update(item.copy(unfinished = unfinished, resolved = false)) }
    }

    /** 在下班清单中把一条未完成事项标记为已处理。 */
    fun resolveUnfinished(item: ChecklistItemEntity) {
        scope.launch { dao.update(item.copy(resolved = true)) }
    }

    /** 在清单末尾新增一项。 */
    fun addItem(contextId: String, title: String) {
        scope.launch {
            dao.insert(
                ChecklistItemEntity(
                    contextId = contextId,
                    title = title,
                    sortOrder = dao.maxSortOrder(contextId) + 1,
                ),
            )
        }
    }

    /** 修改一项的名称，勾选状态保持不变。 */
    fun renameItem(item: ChecklistItemEntity, title: String) {
        scope.launch { dao.update(item.copy(title = title)) }
    }

    fun deleteItem(item: ChecklistItemEntity) {
        scope.launch { dao.delete(item) }
    }

    /** 新建一个自定义情境，排在已有情境的后面。返回新情境的编号。 */
    fun createContext(title: String): String {
        val contextId = "custom_" + UUID.randomUUID().toString().replace("-", "")
        scope.launch {
            contextDao.insert(
                ContextEntity(
                    contextId = contextId,
                    title = title,
                    sortOrder = contextDao.maxSortOrder() + 1,
                ),
            )
        }
        return contextId
    }

    /** 删除一个情境，连同它的清单项和情境设置。 */
    fun deleteContext(contextId: String) {
        scope.launch {
            database.withTransaction {
                dao.deleteByContext(contextId)
                database.settingsDao().deleteContextSetting(contextId)
                contextDao.delete(contextId)
            }
        }
    }

    /** 情境表和清单表中没有数据时，写入八个内置情境和它们的默认清单。 */
    fun initialize() {
        scope.launch {
            if (contextDao.count() == 0) {
                contextDao.insertAll(
                    builtInChecklists.mapIndexed { index, checklist ->
                        ContextEntity(
                            contextId = checklist.contextId,
                            title = checklist.title,
                            sortOrder = index,
                        )
                    },
                )
            }
            if (dao.count() > 0) return@launch
            dao.insertAll(
                builtInChecklists.flatMap { checklist ->
                    checklist.items.mapIndexed { index, title ->
                        ChecklistItemEntity(
                            contextId = checklist.contextId,
                            title = title,
                            sortOrder = index,
                        )
                    }
                },
            )
        }
    }
}
