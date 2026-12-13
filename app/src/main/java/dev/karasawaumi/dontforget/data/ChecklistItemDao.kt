package dev.karasawaumi.dontforget.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChecklistItemDao {

    @Query("SELECT * FROM checklist_item WHERE contextId = :contextId ORDER BY sortOrder, id")
    fun observeByContext(contextId: String): Flow<List<ChecklistItemEntity>>

    /** 所有情境中被标记为未完成事项的清单项。 */
    @Query("SELECT * FROM checklist_item WHERE unfinished = 1 ORDER BY id")
    fun observeUnfinished(): Flow<List<ChecklistItemEntity>>

    @Query("SELECT COUNT(*) FROM checklist_item")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(items: List<ChecklistItemEntity>)

    @Insert
    suspend fun insert(item: ChecklistItemEntity)

    @Update
    suspend fun update(item: ChecklistItemEntity)

    @Delete
    suspend fun delete(item: ChecklistItemEntity)

    @Query("DELETE FROM checklist_item WHERE contextId = :contextId")
    suspend fun deleteByContext(contextId: String)

    /** 该情境最后一条清单项的序号，没有清单项时返回 -1。 */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM checklist_item WHERE contextId = :contextId")
    suspend fun maxSortOrder(contextId: String): Int
}
