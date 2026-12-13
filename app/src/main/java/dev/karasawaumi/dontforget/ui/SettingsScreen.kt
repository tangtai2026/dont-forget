package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.checklist.builtInChecklists
import dev.karasawaumi.dontforget.data.ContextSettingEntity
import dev.karasawaumi.dontforget.data.PlaceIds
import dev.karasawaumi.dontforget.data.withDay
import dev.karasawaumi.dontforget.logic.DEFAULT_TRIP_KEYWORDS
import dev.karasawaumi.dontforget.logic.parseKeywords

/** 正在编辑的设置项。 */
private data class Editing(
    val title: String,
    val description: String,
    val type: ValueType,
    val onConfirm: (Int) -> Unit,
)

/** 设置页的分组。前两组经常改，默认展开。 */
private enum class Group { PLACE, TIME, NOTIFICATION, CONTEXT, ADVANCED }

/**
 * 设置页：查看和修改规格文档第 10 节中的时刻、时长、延迟投递、情境适用星期和情境开关，修改后立即保存。
 * 设置分成“地点”“时间”“通知”“情境”“高级”五组，点组名展开或收起。
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val application = LocalContext.current.applicationContext as DontForgetApp
    val repository = application.settingsRepository
    val reminderRepository = application.reminderRepository
    val settings by repository.observeSettings()
        .collectAsStateWithLifecycle(initialValue = null)
    val contextSettings by repository.observeContextSettings()
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    var editing by remember { mutableStateOf<Editing?>(null) }
    var editingKeywords by remember { mutableStateOf(false) }
    var expanded by rememberSaveable {
        mutableStateOf(setOf(Group.PLACE.name, Group.TIME.name))
    }
    val openEditor: EditRequest = { title, description, type, onConfirm ->
        editing = Editing(title, description, type, onConfirm)
    }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(title = "设置", onBack = onBack)

        // 数据还没有读出来时不显示任何值，避免把默认值当成已保存的值展示。
        val current = settings ?: return@Column
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            userScrollEnabled = true,
        ) {
            item(key = "place") {
                SettingsGroup(title = "地点", expanded = Group.PLACE.name in expanded, onToggle = { expanded = expanded.toggle(Group.PLACE) }) {
                    PlaceBlock(placeId = PlaceIds.HOME, title = "家", onEdit = openEditor)
                    RowDivider()
                    PlaceBlock(placeId = PlaceIds.OFFICE, title = "公司", onEdit = openEditor)
                }
            }
            item(key = "time") {
                SettingsGroup(title = "时间", expanded = Group.TIME.name in expanded, onToggle = { expanded = expanded.toggle(Group.TIME) }) {
                    RowDivider()
                    TimeRow("起床最早时间", "在这之前解锁不算起床", current.wakeEarliestMinutes, openEditor) { minutes ->
                        repository.updateSettings { it.copy(wakeEarliestMinutes = minutes) }
                    }
                    RowDivider()
                    TimeRow("准备睡觉时间", "从这时起，手机静置就提醒", current.bedtimePrepMinutes, openEditor) { minutes ->
                        repository.updateSettings { it.copy(bedtimePrepMinutes = minutes) }
                    }
                    RowDivider()
                    TimeRow("入睡截止时间", "过了这个时间就不再提醒", current.sleepDeadlineMinutes, openEditor) { minutes ->
                        repository.updateSettings { it.copy(sleepDeadlineMinutes = minutes) }
                    }
                    RowDivider()
                    TimeRow("下班兜底时间", "到点还没离开公司，也提醒一次", current.leaveOfficeFallbackMinutes, openEditor) { minutes ->
                        repository.updateSettings { it.copy(leaveOfficeFallbackMinutes = minutes) }
                    }
                    RowDivider()
                    LunchRangeRow(
                        start = current.lunchStartMinutes,
                        end = current.lunchEndMinutes,
                        description = "这段时间离开公司不算下班",
                        onEdit = openEditor,
                        onStartSave = { minutes -> repository.updateSettings { it.copy(lunchStartMinutes = minutes) } },
                        onEndSave = { minutes -> repository.updateSettings { it.copy(lunchEndMinutes = minutes) } },
                    )
                }
            }
            item(key = "notification") {
                SettingsGroup(
                    title = "通知",
                    expanded = Group.NOTIFICATION.name in expanded,
                    onToggle = { expanded = expanded.toggle(Group.NOTIFICATION) },
                ) {
                    RowDivider()
                    ToggleRow("延迟投递", "正在用手机时，等熄屏后再提醒", current.delayedDelivery) { enabled ->
                        repository.updateSettings { it.copy(delayedDelivery = enabled) }
                    }
                    RowDivider()
                    ToggleRow("静默运行", "只记录判断，不发通知", current.quietRun) { enabled -> repository.setQuietRun(enabled) }
                    TestNotificationRow(onSend = { contextId, title ->
                        reminderRepository.remind(contextId, title, reason = "手动测试", delay = false)
                    })
                }
            }
            item(key = "context") {
                SettingsGroup(title = "情境", expanded = Group.CONTEXT.name in expanded, onToggle = { expanded = expanded.toggle(Group.CONTEXT) }) {
                    builtInChecklists.forEachIndexed { index, checklist ->
                        if (index > 0) RowDivider()
                        ContextSettingCard(
                            title = checklist.title,
                            setting = contextSettings[checklist.contextId]
                                ?: ContextSettingEntity(
                            contextId = checklist.contextId,
                            weekDays = ContextSettingEntity.defaultWeekDays(checklist.contextId),
                        ),
                            onToggleEnabled = { enabled ->
                                repository.updateContextSetting(checklist.contextId) {
                                    it.copy(enabled = enabled)
                                }
                            },
                            onToggleDay = { dayIndex, applies ->
                                repository.updateContextSetting(checklist.contextId) {
                                    it.withDay(dayIndex, applies)
                                }
                            },
                        )
                    }
                }
            }
            item(key = "advanced") {
                SettingsGroup(title = "高级", expanded = Group.ADVANCED.name in expanded, onToggle = { expanded = expanded.toggle(Group.ADVANCED) }) {
                    RowDivider()
                    DurationRow(
                        label = "位置防抖时长",
                        description = "位置变化持续多久才算数",
                        value = current.locationDebounceMinutes,
                        unitLabel = "分钟",
                        type = ValueType.MINUTES,
                        onEdit = openEditor,
                    ) { value -> repository.updateSettings { it.copy(locationDebounceMinutes = value) } }
                    RowDivider()
                    DurationRow(
                        label = "WiFi 防抖时长",
                        description = "连上或断开持续多久才算数",
                        value = current.wifiDebounceSeconds,
                        unitLabel = "秒",
                        type = ValueType.SECONDS,
                        onEdit = openEditor,
                    ) { value -> repository.updateSettings { it.copy(wifiDebounceSeconds = value) } }
                    RowDivider()
                    DurationRow(
                        label = "静置防抖时长",
                        description = "手机静止多久算静置",
                        value = current.stillnessDebounceMinutes,
                        unitLabel = "分钟",
                        type = ValueType.MINUTES,
                        onEdit = openEditor,
                    ) { value -> repository.updateSettings { it.copy(stillnessDebounceMinutes = value) } }
                    RowDivider()
                    DurationRow(
                        label = "回家清单等待时长",
                        description = "到家后先等这么久，确认不再出门才提醒",
                        value = current.homeArrivalWaitMinutes,
                        unitLabel = "分钟",
                        type = ValueType.MINUTES,
                        onEdit = openEditor,
                    ) { value -> repository.updateSettings { it.copy(homeArrivalWaitMinutes = value) } }
                    RowDivider()
                    ToggleRow("出门兜底", "没检测到离开家时，到点提醒", current.leaveHomeFallbackEnabled) { enabled ->
                        repository.updateSettings { it.copy(leaveHomeFallbackEnabled = enabled) }
                    }
                    // 出门兜底关闭时不能设定时间。
                    if (current.leaveHomeFallbackEnabled) {
                        RowDivider()
                        TimeRow("出门兜底时间", "到点提醒一次出门清单", current.leaveHomeFallbackMinutes, openEditor) { minutes ->
                            repository.updateSettings { it.copy(leaveHomeFallbackMinutes = minutes) }
                        }
                    }
                    RowDivider()
                    ValueRow(
                        label = "行程关键词",
                        value = keywordsText(parseKeywords(current.tripKeywords)),
                        description = "日程里有这些词就算出远门",
                    ) { editingKeywords = true }                }
            }
        }
    }

    editing?.let { target ->
        ValueSheet(
            title = target.title,
            description = target.description,
            type = target.type,
            onDismiss = { editing = null },
            onConfirm = { value ->
                target.onConfirm(value)
                editing = null
            },
        )
    }
    if (editingKeywords) {
        TextInputDialog(
            title = "行程关键词",
            message = "日程标题里有这些词之一时，视为出远门。多个词之间用逗号分隔。",
            initial = settings?.tripKeywords ?: DEFAULT_TRIP_KEYWORDS,
            hint = null,
            onDismiss = { editingKeywords = false },
            onConfirm = { value ->
                repository.updateSettings { it.copy(tripKeywords = value.trim()) }
                editingKeywords = false
            },
        )
    }
}

/** 一组展开或收起。 */
private fun Set<String>.toggle(group: Group): Set<String> {
    val next = toMutableSet()
    if (!next.remove(group.name)) next.add(group.name)
    return next
}

/** 关键词用顿号连接显示，一个都没有时提示还没有设置。 */
private fun keywordsText(keywords: List<String>): String = keywords.joinToString("、").ifEmpty { "未设置" }
