package dev.karasawaumi.dontforget.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 记录的种类。后续各票的信号（解锁、熄屏、位置等）会在这里增加。 */
enum class EventKind {
    /** 一个时间点到达了。这类记录说明当时为什么提醒或为什么不提醒。 */
    TIME_REACHED,

    /** 一次判断：认为情境发生了，并发出了提醒。 */
    JUDGMENT,

    /** 手机被解锁了。每次解锁都记一条，判断起床时从这些记录和判断记录推导。 */
    UNLOCK,

    /** 手机的屏幕熄灭了。每次熄屏都记一条。 */
    SCREEN_OFF,

    /** 手机熄屏并静置达到了静置防抖时长。这类记录说明当时为什么提醒或为什么不提醒。 */
    STILLNESS,

    /**
     * 位置状态改变，或者对出门、回家、到公司、下班做出了不提醒的判断。
     * result 是新的状态（“在家”“外出”“在公司”“位置未知”），或者是“不提醒”；reason 是依据。
     */
    PLACE_STATE,
}

/** 用户对一条判断记录的标记。 */
enum class Mark(val label: String) {
    CORRECT("对"),
    WRONG("不对"),
}

/**
 * 带时间戳的记录。所有信号和判断都写入这张表（规格文档第 12.3 节）。
 */
@Entity(tableName = "event_record")
data class EventRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val kind: EventKind,
    val contextId: String,
    val contextTitle: String,
    /** 判断结果或处理结果，例如“已提醒”“不提醒”。 */
    val result: String,
    /** 依据的原因。 */
    val reason: String,
    val mark: Mark? = null,
)

@Dao
interface EventRecordDao {

    @Insert
    suspend fun insert(event: EventRecordEntity)

    /** dayStart 之后的全部记录。 */
    @Query("SELECT * FROM event_record WHERE at >= :dayStart ORDER BY at")
    suspend fun since(dayStart: Long): List<EventRecordEntity>

    /** 全部判断记录，按时间从新到旧。 */
    @Query("SELECT * FROM event_record WHERE kind = 'JUDGMENT' ORDER BY at DESC, id DESC")
    fun observeJudgments(): Flow<List<EventRecordEntity>>

    @Query("UPDATE event_record SET mark = :mark WHERE id = :id")
    suspend fun mark(id: Long, mark: Mark)

    /** 最近一次位置状态记录，不包括“不提醒”的记录。 */
    @Query("SELECT * FROM event_record WHERE kind = 'PLACE_STATE' AND contextTitle = '位置状态' ORDER BY at DESC, id DESC LIMIT 1")
    suspend fun lastPlaceState(): EventRecordEntity?

    /**
     * 最近一次状态变为“在家”之后的第一条位置状态记录，这一轮外出从它开始。
     * 离开公司直接回到家时前一条状态是“在公司”，只看最近一条记录会找不到外出的起点。没有时为 null。
     */
    @Query(
        "SELECT * FROM event_record WHERE kind = 'PLACE_STATE' AND contextTitle = '位置状态' " +
            "AND at > (SELECT MAX(at) FROM event_record WHERE kind = 'PLACE_STATE' AND contextTitle = '位置状态' AND result = '在家') " +
            "ORDER BY at, id LIMIT 1",
    )
    suspend fun firstAwayFromHome(): EventRecordEntity?
}
