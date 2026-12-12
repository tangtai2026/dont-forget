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
)
