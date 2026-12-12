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
)

@Dao
interface ReminderRecordDao {

    @Insert
    suspend fun insert(record: ReminderRecordEntity): Long

    /** 结束这一轮：记录处理方式和时间。 */
    @Query(
        "UPDATE reminder_record SET handledAt = :handledAt, handling = :handling " +
            "WHERE id = :id AND handledAt IS NULL",
    )
    suspend fun handle(id: Long, handling: Handling, handledAt: Long)

    /** 一个情境最近的一次提醒。 */
    @Query("SELECT * FROM reminder_record WHERE contextId = :contextId ORDER BY triggeredAt DESC, id DESC LIMIT 1")
    fun observeLatest(contextId: String): Flow<ReminderRecordEntity?>
}
