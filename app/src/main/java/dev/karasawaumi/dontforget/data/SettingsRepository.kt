package dev.karasawaumi.dontforget.data

import dev.karasawaumi.dontforget.checklist.builtInChecklists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 设置的读取、修改和初始化。 */
class SettingsRepository(
    database: AppDatabase,
    private val scope: CoroutineScope,
) {
    private val dao = database.settingsDao()

    /** 表中还没有数据时，返回默认值。 */
    fun observeSettings(): Flow<SettingsEntity> =
        dao.observeSettings().map { it ?: SettingsEntity() }

    /** 情境编号到该情境设置的对应关系。表中还没有数据的情境，返回默认值。 */
    fun observeContextSettings(): Flow<Map<String, ContextSettingEntity>> =
        dao.observeContextSettings().map { stored ->
            builtInChecklists.associate { checklist ->
                val contextId = checklist.contextId
                contextId to (stored.firstOrNull { it.contextId == contextId }
                    ?: ContextSettingEntity(contextId, ContextSettingEntity.defaultWeekDays(contextId)))
            }
        }

    /** 当前生效的设置。 */
    suspend fun currentSettings(): SettingsEntity = dao.getSettings() ?: SettingsEntity()

    /** 修改设置。transform 收到当前生效的设置，返回修改后的设置。 */
    fun updateSettings(transform: (SettingsEntity) -> SettingsEntity) {
        scope.launch { dao.upsert(transform(dao.getSettings() ?: SettingsEntity())) }
    }

    /** 修改一个情境的设置。transform 收到该情境当前的设置，返回修改后的设置。 */
    fun updateContextSetting(contextId: String, transform: (ContextSettingEntity) -> ContextSettingEntity) {
        scope.launch {
            val current = dao.getContextSetting(contextId)
                ?: ContextSettingEntity(contextId, ContextSettingEntity.defaultWeekDays(contextId))
            dao.upsert(transform(current))
        }
    }

    /** 表中没有数据时，为八个情境写入默认的开关和适用星期。 */
    fun initialize() {
        scope.launch {
            if (dao.countContextSettings() > 0) return@launch
            dao.insertAll(
                builtInChecklists.map { checklist ->
                    ContextSettingEntity(
                        contextId = checklist.contextId,
                        weekDays = ContextSettingEntity.defaultWeekDays(checklist.contextId),
                    )
                },
            )
        }
    }
}
