package dev.karasawaumi.dontforget.data

import dev.karasawaumi.dontforget.checklist.builtInChecklists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** 清单的读取、勾选和初始化。 */
class ChecklistRepository(
    database: AppDatabase,
    private val scope: CoroutineScope,
) {
    private val dao = database.checklistItemDao()

    fun observeItems(contextId: String): Flow<List<ChecklistItemEntity>> =
        dao.observeByContext(contextId)

    fun toggle(item: ChecklistItemEntity) {
        scope.launch { dao.update(item.copy(checked = !item.checked)) }
    }

    /** 表中没有数据时，写入八个情境的默认清单。 */
    fun initialize() {
        scope.launch {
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
