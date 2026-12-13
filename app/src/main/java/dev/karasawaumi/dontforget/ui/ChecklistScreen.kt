package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.checklist.builtInContextIds
import dev.karasawaumi.dontforget.data.ChecklistItemEntity
import dev.karasawaumi.dontforget.data.unfinishedItems
import dev.karasawaumi.dontforget.logic.CalendarEvent
import dev.karasawaumi.dontforget.logic.contextIds
import dev.karasawaumi.dontforget.logic.eventTimeText
import dev.karasawaumi.dontforget.logic.eventTitle
import dev.karasawaumi.dontforget.logic.mergeItems
import dev.karasawaumi.dontforget.ui.theme.LocalExtraColors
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
    val application = LocalContext.current.applicationContext as DontForgetApp
    val repository = application.checklistRepository
    val items by repository.observeItems(contextId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    // 是否处于编辑状态。编辑状态下点击一行不再勾选，而是显示修改和删除。
    var editing by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ChecklistDialog?>(null) }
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
    // 规格文档第 6.5 节：所有情境里被标记为未完成事项的清单项，下班清单会把还没有处理的列出来。
    val unfinished by repository.observeUnfinished()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val contextList by repository.observeContexts().collectAsStateWithLifecycle(initialValue = emptyList())
    val contextTitles = contextList.associate { it.contextId to it.title }
    var unfinishedExpanded by rememberSaveable { mutableStateOf(false) }
    var eventsExpanded by rememberSaveable { mutableStateOf(true) }
    // 起床清单下方的今日日程（规格文档第 6.3 节）。没有日历权限或今天没有日程时不显示。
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
    val handled = latestRound?.handling
    val pending = unfinishedItems(unfinished)
    val done = shownItems.count { it.checked }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(title = title, onBack = onBack) {
            AccentText(text = if (editing) "完成" else "编辑", onClick = { editing = !editing })
        }
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            item(key = "progress") {
                Column(modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 14.dp)) {
                    val text2 = MaterialTheme.colorScheme.onSurfaceVariant
                    Row {
                        Text(text = "已完成 $done / ${shownItems.size}", style = MaterialTheme.typography.bodySmall, color = text2)
                        Spacer(modifier = Modifier.weight(1f))
                        Text(text = contextHint(contextId), style = MaterialTheme.typography.bodySmall, color = text2)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { if (shownItems.isEmpty()) 0f else done.toFloat() / shownItems.size },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer,
                        strokeCap = StrokeCap.Round,
                        // 右端不画圆点，和设计稿里的细进度条一致。
                        drawStopIndicator = {},
                    )
                }
            }
            // 最近的一轮已经处理，并且之后没有新的提醒时，显示处理方式。
            if (handled != null) {
                item(key = "handled") {
                    HandledBanner(text = "本轮已处理 · ${handled.label}")
                }
            }
            if (!editing && mergedItems.isNotEmpty()) {
                item(key = "merged_note") {
                    HintText(text = "这一轮把 ${mergedRound?.contextTitle} 的清单合并成了一份，重复的清单项只保留一份。")
                }
            }
            if (shownItems.isNotEmpty()) {
                item(key = "items") {
                    AppCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        shownItems.forEach { item ->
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
                    }
                }
            }
            if (items.size > RECOMMENDED_ITEM_COUNT) {
                item(key = "trim_hint") {
                    HintText(
                        text = "清单已有 ${items.size} 项，建议精简到 ${RECOMMENDED_ITEM_COUNT} 项以内。仍然可以继续添加。",
                        alert = true,
                    )
                }
            }
            item(key = "add_item") {
                AppCard(modifier = Modifier.padding(top = 12.dp), contentPadding = PaddingValues(0.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { dialog = ChecklistDialog.AddItem(contextId) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = IconAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp).size(18.dp),
                        )
                        Text(
                            text = "新增清单项",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                        )
                    }
                }
            }
            // 规格文档第 6.5 节：下班清单里，有还没有处理的未完成事项时才显示这一项，点击后展开。
            if (contextId == ContextIds.LEAVE_OFFICE && !editing && pending.isNotEmpty()) {
                item(key = "unfinished") {
                    AppCard(modifier = Modifier.padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                        ExpandHeader(title = "未完成事项", expanded = unfinishedExpanded, onToggle = { unfinishedExpanded = !unfinishedExpanded }) {
                            CountTag(count = pending.size)
                        }
                        if (unfinishedExpanded) {
                            pending.forEach { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${entry.title} · ${contextTitles[entry.contextId] ?: entry.contextId}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    AccentText(text = "标记为已处理", onClick = { repository.resolveUnfinished(entry) })
                                }
                            }
                        }
                    }
                }
            }
            // 日程只用于查看：不能勾选，也不算进清单项的数量。
            if (hasCalendarPermission && events.isNotEmpty()) {
                item(key = "events") {
                    AppCard(modifier = Modifier.padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                        ExpandHeader(title = "今日日程", expanded = eventsExpanded, onToggle = { eventsExpanded = !eventsExpanded }) {
                            Text(text = "${events.size} 项", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (eventsExpanded) {
                            events.forEach { event ->
                                Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp)) {
                                    Text(
                                        text = eventTimeText(event),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(90.dp),
                                    )
                                    Text(text = eventTitle(event), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
            if (editing) {
                item(key = "edit_hint") { HintText(text = "点“更多”可以删除这一项，或者把它标记为未完成事项。") }
            }
            // 内置的八个情境不能删除。
            if (editing && contextId !in builtInContextIds) {
                item(key = "delete_context") {
                    AppCard(contentPadding = PaddingValues(0.dp)) {
                        DangerText(
                            text = "删除情境",
                            onClick = { dialog = ChecklistDialog.DeleteContext(contextId, title) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    when (val target = dialog) {
        is ChecklistDialog.AddItem -> TextInputDialog(
            title = "新增清单项",
            message = "写下一项要做的事。",
            initial = "",
            hint = "例如：钥匙",
            onDismiss = { dialog = null },
            onConfirm = { text ->
                repository.addItem(target.contextId, text)
                dialog = null
            },
        )

        is ChecklistDialog.RenameItem -> TextInputDialog(
            title = "修改清单项",
            message = null,
            initial = target.item.title,
            hint = null,
            onDismiss = { dialog = null },
            onConfirm = { text ->
                repository.renameItem(target.item, text)
                dialog = null
            },
        )

        is ChecklistDialog.DeleteItem -> ConfirmDialog(
            title = "删除清单项",
            message = "确定删除「${target.item.title}」吗？",
            confirmText = "删除",
            danger = true,
            onDismiss = { dialog = null },
            onConfirm = {
                repository.deleteItem(target.item)
                dialog = null
            },
        )

        is ChecklistDialog.DeleteContext -> ConfirmDialog(
            title = "删除“${target.title}”？",
            message = "这个情境和它的清单会一起删除，删除后无法恢复。",
            confirmText = "删除",
            danger = true,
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

/** 提示文字。alert 为真时前面带一个陶土色的感叹号，用于需要用户注意的提示。 */
@Composable
private fun HintText(text: String, alert: Boolean = false) {
    Row(modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)) {
        if (alert) {
            Icon(
                imageVector = IconAlert,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 2.dp).size(14.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 最近一轮的处理结果，浅绿底的提示条。 */
@Composable
private fun HandledBanner(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(scheme.primaryContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = IconCheck, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = scheme.primary)
    }
}

/** 小圆点里的数量，例如未完成事项有几项。 */
@Composable
private fun CountTag(count: Int) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** 圆形勾选框：没有勾选时是空心圆，勾选后是墨绿实心并打勾。 */
@Composable
private fun CircleCheck(checked: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val shape = CircleShape
    if (checked) {
        Box(Modifier.size(26.dp).background(scheme.primary, shape), contentAlignment = Alignment.Center) {
            Icon(imageVector = IconCheck, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
    } else {
        Box(Modifier.size(26.dp).border(2.dp, MaterialTheme.colorScheme.outline, shape))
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
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleCheck(checked = item.checked)
        Spacer(modifier = Modifier.width(14.dp))
        // 勾选后文字变灰并加删除线。
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (item.checked) LocalExtraColors.current.text3 else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (item.checked) TextDecoration.LineThrough else null,
        )
    }
}

/** 编辑状态下的一行：名称在左，右边是“修改”和“更多”。更多里是删除和标记为未完成事项。 */
@Composable
private fun EditableItemRow(
    item: ChecklistItemEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkUnfinished: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val text2 = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = item.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        AccentText(text = "修改", onClick = onEdit)
        Box {
            Text(
                text = "更多",
                style = MaterialTheme.typography.labelLarge,
                color = text2,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable { menuOpen = true }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text(text = "删除") }, onClick = { menuOpen = false; onDelete() })
                DropdownMenuItem(
                    text = { Text(text = if (item.unfinished) "取消未完成事项" else "标记为未完成事项") },
                    onClick = { menuOpen = false; onMarkUnfinished() },
                )
            }
        }
    }
}
