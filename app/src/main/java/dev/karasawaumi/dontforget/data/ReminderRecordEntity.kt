package dev.karasawaumi.dontforget.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 规格文档第 11.1 节：一次提醒的处理结果。 */
enum class Handling(val label: String) {
    DONE("完成"),
    SKIP("跳过"),
    SHOULD_NOT_REMIND("不该提醒"),
}

/** 一条提醒记录：某次提醒的情境、触发原因和时间，以及用户的处理结果。 */
@Entity(tableName = "reminder_record")
data class ReminderRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contextId: String,
    val contextTitle: String,
    val reason: String,
    /** 发出提醒的时间。 */
    val triggeredAt: Long,
    /** 用户处理这一轮的时间，还没有处理时为空。 */
    val handledAt: Long? = null,
    val handling: Handling? = null,
    /** 合并进这一轮提醒的其他情境的编号，用逗号分隔。没有合并时为空。 */
    val mergedContextIds: String? = null,
)

@Dao
interface ReminderRecordDao {

    @Insert
    suspend fun insert(record: ReminderRecordEntity): Long

    /** 这些情境中最近的一轮还没有处理的提醒。 */
    @Query(
        "SELECT * FROM reminder_record WHERE contextId IN (:contextIds) AND handledAt IS NULL " +
            "ORDER BY triggeredAt DESC LIMIT 1",
    )
    suspend fun latestUnhandled(contextIds: List<String>): ReminderRecordEntity?

    /** 把另一个情境合并进一轮还没有处理的提醒。 */
    @Query(
        "UPDATE reminder_record SET mergedContextIds = :mergedContextIds, contextTitle = :title, reason = :reason " +
            "WHERE id = :id AND handledAt IS NULL",
    )
    suspend fun merge(id: Long, mergedContextIds: String, title: String, reason: String)

    /** 结束这一轮：记录处理方式和时间。 */
    @Query(
        "UPDATE reminder_record SET handledAt = :handledAt, handling = :handling " +
            "WHERE id = :id AND handledAt IS NULL",
    )
    suspend fun handle(id: Long, handling: Handling, handledAt: Long)

    /** 一个情境最近的一次提醒。 */
    @Query("SELECT * FROM reminder_record WHERE contextId = :contextId ORDER BY triggeredAt DESC, id DESC LIMIT 1")
    fun observeLatest(contextId: String): Flow<ReminderRecordEntity?>

    /** 全部提醒记录，用来统计处理率和跳过率。 */
    @Query("SELECT * FROM reminder_record")
    fun observeAll(): Flow<List<ReminderRecordEntity>>
}
