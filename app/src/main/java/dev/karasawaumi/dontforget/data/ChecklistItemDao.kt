package dev.karasawaumi.dontforget.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChecklistItemDao {

    @Query("SELECT * FROM checklist_item WHERE contextId = :contextId ORDER BY sortOrder, id")
    fun observeByContext(contextId: String): Flow<List<ChecklistItemEntity>>

    @Query("SELECT COUNT(*) FROM checklist_item")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(items: List<ChecklistItemEntity>)

    @Update
    suspend fun update(item: ChecklistItemEntity)
}
