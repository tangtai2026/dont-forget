package dev.karasawaumi.dontforget.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一条清单项。情境和清单项都保存在这张表里：
 * 同一个 contextId 下的全部清单项，组成该情境的清单。
 */
@Entity(tableName = "checklist_item", indices = [Index("contextId")])
data class ChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contextId: String,
    val title: String,
    val sortOrder: Int,
    val checked: Boolean = false,
    /** 用户把它标记为“未完成事项”（规格文档第 6.5 节）。 */
    val unfinished: Boolean = false,
    /** 用户已经在下班清单中把它标记为已处理，之后不再出现。 */
    val resolved: Boolean = false,
)

/** 下班清单里显示的未完成事项：被标记过，并且还没有标记为已处理。 */
fun unfinishedItems(items: List<ChecklistItemEntity>): List<ChecklistItemEntity> =
    items.filter { it.unfinished && !it.resolved }
