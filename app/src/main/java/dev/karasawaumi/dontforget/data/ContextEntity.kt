package dev.karasawaumi.dontforget.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 一个情境。内置的八个情境和用户新建的情境都保存在这张表里，
 * 用 contextId 与清单项对应。内置情境的编号见 ContextIds。
 */
@Entity(tableName = "context")
data class ContextEntity(
    @PrimaryKey val contextId: String,
    val title: String,
    val sortOrder: Int,
)

@Dao
interface ContextDao {

    @Query("SELECT * FROM context ORDER BY sortOrder, contextId")
    fun observeAll(): Flow<List<ContextEntity>>

    @Query("SELECT COUNT(*) FROM context")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM context")
    suspend fun maxSortOrder(): Int

    @Query("SELECT * FROM context WHERE contextId = :contextId")
    suspend fun get(contextId: String): ContextEntity?

    @Query("DELETE FROM context WHERE contextId = :contextId")
    suspend fun delete(contextId: String)

    @Insert
    suspend fun insert(context: ContextEntity)

    @Insert
    suspend fun insertAll(contexts: List<ContextEntity>)
}
