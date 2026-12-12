package dev.karasawaumi.dontforget.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {

    @Query("SELECT * FROM settings WHERE id = 1")
    fun observeSettings(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun getSettings(): SettingsEntity?

    @Upsert
    suspend fun upsert(settings: SettingsEntity)

    @Query("SELECT * FROM context_setting")
    fun observeContextSettings(): Flow<List<ContextSettingEntity>>

    @Query("SELECT * FROM context_setting WHERE contextId = :contextId")
    suspend fun getContextSetting(contextId: String): ContextSettingEntity?

    @Query("SELECT COUNT(*) FROM context_setting")
    suspend fun countContextSettings(): Int

    @Upsert
    suspend fun upsert(setting: ContextSettingEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(settings: List<ContextSettingEntity>)

    @Query("DELETE FROM context_setting WHERE contextId = :contextId")
    suspend fun deleteContextSetting(contextId: String)
}
