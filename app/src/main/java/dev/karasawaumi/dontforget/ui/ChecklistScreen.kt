package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.checklist.builtInContextIds
import dev.karasawaumi.dontforget.data.ChecklistItemEntity
import dev.karasawaumi.dontforget.logic.CalendarEvent
import dev.karasawaumi.dontforget.logic.eventTimeText
import dev.karasawaumi.dontforget.data.unfinishedItems
import dev.karasawaumi.dontforget.logic.eventTitle
import dev.karasawaumi.dontforget.logic.contextIds
import dev.karasawaumi.dontforget.logic.mergeItems
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first

/** 规格文档第 6.4 节：每份清单的建议项数。超过时提示精简，不阻止继续添加。 */
internal const val RECOMMENDED_ITEM_COUNT = 7

/** 清单页上正在显示的对话框。 */
private sealed interface ChecklistDialog {
    data class AddItem(val contextId: String) : ChecklistDialog
    data class RenameItem(val item: ChecklistItemEntity) : ChecklistDialog
    data class DeleteItem(val item: ChecklistItemEntity) : ChecklistDialog
    data class DeleteContext(val contextId: String, val title: String) : ChecklistDialog
}

/**
 * 清单页：显示一个情境的全部清单项，每项可以勾选和取消勾选。
 * 进入编辑状态后可以修改和删除清单项。只有用户新建的情境才有“删除情境”。
 */
@Composable
fun ChecklistScreen(contextId: String, title: String, onBack: () -> Unit) {
    val repository = (LocalContext.current.applicationContext as DontForgetApp).checklistRepository
    val items by repository.observeItems(contextId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    // 是否处于编辑状态。编辑状态下点击一行不再勾选，而是显示修改和删除。
    var editing by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ChecklistDialog?>(null) }
    val application = LocalContext.current.applicationContext as DontForgetApp
    val latestRound by application.reminderRepository
        .observeLatestRound(contextId)
        .collectAsStateWithLifecycle(initialValue = null)
    // 规格文档第 3.4 节：行程情境与日常情境合并提醒时，这一轮把几份清单合成一份显示。
    // 合并只发生在行程情境和日常情境之间，所以要看这两个情境最近的一轮提醒。
    val tripRound by application.reminderRepository.observeLatestRound(ContextIds.TRIP)
        .collectAsStateWithLifecycle(initialValue = null)
    val mergedRound = listOfNotNull(latestRound, tripRound).firstOrNull {
        it.handling == null && it.mergedContextIds != null && contextId in it.contextIds()
    }
    val mergedItems by produceState<List<ChecklistItemEntity>>(initialValue = emptyList(), mergedRound?.id, contextId) {
        value = if (mergedRound == null) emptyList() else {
            mergeItems(mergedRound.contextIds().map { repository.observeItems(it).first() }, name = { it.title })
        }
    }
    // 显示用的清单项：合并提醒时是合并后的清单，编辑时仍是这个情境自己的清单。
    val shownItems = if (!editing && mergedItems.isNotEmpty()) mergedItems else items
    // 起床清单下方的今日日程（规格文档第 6.3 节）。没有日历权限或今天没有日程时不显示。
    // 规格文档第 6.5 节：所有情境里被标记为未完成事项的清单项，下班清单会把还没有处理的列出来。
    val unfinished by repository.observeUnfinished()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val contextList by repository.observeContexts().collectAsStateWithLifecycle(initialValue = emptyList())
    val contextTitles = contextList.associate { it.contextId to it.title }
    var unfinishedExpanded by rememberSaveable { mutableStateOf(false) }
    val hasCalendarPermission = contextId == ContextIds.WAKE && application.calendarRepository.hasPermission()
    var events by remember { mutableStateOf<List<CalendarEvent>>(emptyList()) }
    // 每次回到前台时重新读取，用户从日历返回后日程会跟着更新。
    var resumeKey by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeKey++
        onPauseOrDispose { }
    }
    LaunchedEffect(hasCalendarPermission, resumeKey) {
        if (hasCalendarPermission) events = application.calendarRepository.todayEvents()
    }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(text = "返回") }
            Text(text = title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { editing = !editing }) {
                Text(text = if (editing) "完成编辑" else "编辑清单")
            }
        }
        LazyColumn {
            // 最近的一轮已经处理，并且之后没有新的提醒时，显示处理方式。
            val handling = latestRound?.handling
            if (handling != null) {
                item(key = "handled") {
                    Text(
                        text = "本轮已处理（${handling.label}）",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (items.size > RECOMMENDED_ITEM_COUNT) {
                item(key = "trim_hint") {
                    Text(
                        text = "清单已有 ${items.size} 项，超过 ${RECOMMENDED_ITEM_COUNT} 项，建议精简。仍可继续添加。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            if (!editing && mergedItems.isNotEmpty()) {
                item(key = "merged_note") {
                    Text(
                        text = "这一轮把 ${mergedRound?.contextTitle} 的清单合并成了一份，重复的清单项只保留一份。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            items(shownItems, key = { it.id }) { item ->
                if (editing) {
                    EditableItemRow(
                        item = item,
                        onEdit = { dialog = ChecklistDialog.RenameItem(item) },
                        onDelete = { dialog = ChecklistDialog.DeleteItem(item) },
                        onMarkUnfinished = { repository.markUnfinished(item, !item.unfinished) },
                    )
                } else {
                    ChecklistItemRow(item = item, onToggle = { repository.toggle(item) })
                }
            }
            item(key = "add_item") {
                TextButton(
                    onClick = { dialog = ChecklistDialog.AddItem(contextId) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) { Text(text = "新增清单项") }
            }
            // 规格文档第 6.5 节：下班清单里，有还没有处理的未完成事项时才显示这一项，点击后展开。
            val pending = unfinishedItems(unfinished)
            if (contextId == ContextIds.LEAVE_OFFICE && !editing && pending.isNotEmpty()) {
                item(key = "unfinished_header") {
                    Text(
                        text = if (unfinishedExpanded) "收起未完成事项" else "未完成事项（${pending.size}）",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { unfinishedExpanded = !unfinishedExpanded }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                if (unfinishedExpanded) {
                    items(pending, key = { "unfinished_${it.id}" }) { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${entry.title}（${contextTitles[entry.contextId] ?: entry.contextId}）",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { repository.resolveUnfinished(entry) }) { Text(text = "标记为已处理") }
                        }
                    }
                }
            }
            // 内置的八个情境不能删除。
            if (contextId !in builtInContextIds) {
                item(key = "delete_context") {
                    TextButton(
                        onClick = { dialog = ChecklistDialog.DeleteContext(contextId, title) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) { Text(text = "删除情境") }
                }
            }
            // 日程只用于查看：不能勾选，也不算进清单项的数量。
            if (hasCalendarPermission && events.isNotEmpty()) {
                item(key = "events_header") {
                    Text(
                        text = "今日日程",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                itemsIndexed(events, key = { index, _ -> "event_$index" }) { _, event ->
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(
                            text = eventTimeText(event),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.width(140.dp),
                        )
                        Text(text = eventTitle(event), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }

    when (val target = dialog) {
        is ChecklistDialog.AddItem -> TextInputDialog(
            title = "新增清单项",
            initial = "",
            onDismiss = { dialog = null },
            onConfirm = { text ->
                repository.addItem(target.contextId, text)
                dialog = null
            },
        )

        is ChecklistDialog.RenameItem -> TextInputDialog(
            title = "修改清单项",
            initial = target.item.title,
            onDismiss = { dialog = null },
            onConfirm = { text ->
                repository.renameItem(target.item, text)
                dialog = null
            },
        )

        is ChecklistDialog.DeleteItem -> ConfirmDialog(
            title = "删除清单项",
            message = "确定删除「${target.item.title}」吗？",
            onDismiss = { dialog = null },
            onConfirm = {
                repository.deleteItem(target.item)
                dialog = null
            },
        )

        is ChecklistDialog.DeleteContext -> ConfirmDialog(
            title = "删除情境",
            message = "确定删除「${target.title}」吗？它的清单项也会一起删除。",
            onDismiss = { dialog = null },
            onConfirm = {
                repository.deleteContext(target.contextId)
                dialog = null
                onBack()
            },
        )

        null -> Unit
    }
}

/** 清单的一行，点击整行切换勾选。 */
@Composable
private fun ChecklistItemRow(item: ChecklistItemEntity, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 把整行作为勾选区域，点击文字和方框以外的位置也能切换。
            .toggleable(value = item.checked, role = Role.Checkbox, onValueChange = { onToggle() })
            // 把文字和勾选状态放在同一个可访问性节点上，读屏工具和验收脚本都能读到“某一项已勾选”。
            .clearAndSetSemantics {
                text = AnnotatedString(item.title)
                role = Role.Checkbox
                toggleableState = ToggleableState(item.checked)
                onClick { onToggle(); true }
            }
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = item.checked, onCheckedChange = null)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = item.title, style = MaterialTheme.typography.bodyLarge)
    }
}

/** 编辑状态下的一行：名称在左，右边是修改和删除两个操作。 */
@Composable
private fun EditableItemRow(
    item: ChecklistItemEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkUnfinished: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        TextButton(onClick = onEdit) { Text(text = "修改") }
        TextButton(onClick = onDelete) { Text(text = "删除") }
        TextButton(onClick = onMarkUnfinished) {
            Text(text = if (item.unfinished) "取消未完成事项" else "标记为未完成事项")
        }
    }
}
