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

    /** 开启或关闭静默运行。重新开启时，静默运行期从现在重新计算。 */
    fun setQuietRun(enabled: Boolean) {
        scope.launch {
            val current = dao.getSettings() ?: SettingsEntity()
            dao.upsert(
                current.copy(
                    quietRun = enabled,
                    // 关闭时保留原来的开始时刻，重新开启时才改为当前时间。
                    quietRunStartAt = if (enabled) System.currentTimeMillis() else current.quietRunStartAt,
                ),
            )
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
        // 规格文档第 8.2 节：静默运行期从首次启动开始计算。
        scope.launch {
            val settings = dao.getSettings() ?: SettingsEntity()
            // 升级上来的安装静默运行是关闭的，不写入开始时刻，用户重新开启时再写入。
            if (settings.quietRun && settings.quietRunStartAt == 0L) dao.upsert(settings.copy(quietRunStartAt = System.currentTimeMillis()))
        }
    }
}
