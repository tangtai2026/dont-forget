package dev.karasawaumi.dontforget

import dev.karasawaumi.dontforget.data.ChecklistItemEntity
import dev.karasawaumi.dontforget.data.unfinishedItems
import org.junit.Assert.assertEquals
import org.junit.Test

/** 下班清单里未完成事项的筛选规则（规格文档第 6.5 节）。清单项是构造的。 */
class UnfinishedItemsTest {

    private fun item(id: Long, title: String, unfinished: Boolean, resolved: Boolean = false) =
        ChecklistItemEntity(id = id, contextId = "home", title = title, sortOrder = 0, unfinished = unfinished, resolved = resolved)

    @Test
    fun `被标记为未完成事项并且还没有处理的清单项会出现在下班清单里`() {
        val pending = item(1, "交报告", unfinished = true)

        assertEquals(listOf(pending), unfinishedItems(listOf(pending)))
    }

    @Test
    fun `没有标记过的清单项不出现`() {
        assertEquals(emptyList<ChecklistItemEntity>(), unfinishedItems(listOf(item(1, "钥匙", unfinished = false))))
    }

    @Test
    fun `标记为已处理之后不再出现`() {
        assertEquals(emptyList<ChecklistItemEntity>(), unfinishedItems(listOf(item(1, "交报告", unfinished = true, resolved = true))))
    }

    @Test
    fun `取消标记后不再出现，重新标记后又出现`() {
        val cancelled = item(1, "交报告", unfinished = false)
        val markedAgain = cancelled.copy(unfinished = true)

        assertEquals(emptyList<ChecklistItemEntity>(), unfinishedItems(listOf(cancelled)))
        assertEquals(listOf(markedAgain), unfinishedItems(listOf(markedAgain)))
    }
}
