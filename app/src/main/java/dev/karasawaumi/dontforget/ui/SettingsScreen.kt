package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
    val type: ValueType,
    val onConfirm: (Int) -> Unit,
)

/** 设置页：查看和修改规格文档第 10 节中的时刻、时长、延迟投递、情境适用星期和情境开关，修改后立即保存。 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val repository = (LocalContext.current.applicationContext as DontForgetApp).settingsRepository
    val reminderRepository = (LocalContext.current.applicationContext as DontForgetApp).reminderRepository
    val settings by repository.observeSettings()
        .collectAsStateWithLifecycle(initialValue = null)
    val contextSettings by repository.observeContextSettings()
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    var editing by remember { mutableStateOf<Editing?>(null) }
    var editingKeywords by remember { mutableStateOf(false) }
    val openEditor: EditRequest = { title, type, onConfirm ->
        editing = Editing(title, type, onConfirm)
    }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(text = "返回") }
            Text(text = "设置", style = MaterialTheme.typography.titleLarge)
        }

        // 数据还没有读出来时不显示任何值，避免把默认值当成已保存的值展示。
        val current = settings ?: return@Column
        LazyColumn {
            item { SectionHeader("地点") }
            item { PlaceCard(PlaceIds.HOME, "家", openEditor) }
            item { PlaceCard(PlaceIds.OFFICE, "公司", openEditor) }
            item { SectionHeader("时间") }
            item {
                TimeRow("起床最早时间", current.wakeEarliestMinutes, openEditor) { minutes ->
                    repository.updateSettings { it.copy(wakeEarliestMinutes = minutes) }
                }
            }
            item {
                TimeRow("下班兜底时间", current.leaveOfficeFallbackMinutes, openEditor) { minutes ->
                    repository.updateSettings { it.copy(leaveOfficeFallbackMinutes = minutes) }
                }
            }
            item {
                ToggleRow("出门兜底", current.leaveHomeFallbackEnabled) { enabled ->
                    repository.updateSettings { it.copy(leaveHomeFallbackEnabled = enabled) }
                }
            }
            item {
                if (current.leaveHomeFallbackEnabled) {
                    TimeRow("出门兜底时间", current.leaveHomeFallbackMinutes, openEditor) { minutes ->
                        repository.updateSettings { it.copy(leaveHomeFallbackMinutes = minutes) }
                    }
                } else {
                    // 出门兜底关闭时不能设定时间。
                    ValueRow(label = "出门兜底时间", value = "未开启", onClick = null)
                }
            }
            item {
                TimeRow("准备睡觉时间", current.bedtimePrepMinutes, openEditor) { minutes ->
                    repository.updateSettings { it.copy(bedtimePrepMinutes = minutes) }
                }
            }
            item {
                TimeRow("入睡截止时间", current.sleepDeadlineMinutes, openEditor) { minutes ->
                    repository.updateSettings { it.copy(sleepDeadlineMinutes = minutes) }
                }
            }
            item {
                LunchRangeRow(
                    start = current.lunchStartMinutes,
                    end = current.lunchEndMinutes,
                    onEdit = openEditor,
                    onStartSave = { minutes ->
                        repository.updateSettings { it.copy(lunchStartMinutes = minutes) }
                    },
                    onEndSave = { minutes ->
                        repository.updateSettings { it.copy(lunchEndMinutes = minutes) }
                    },
                )
            }

            item { SectionHeader("时长") }
            item {
                DurationRow(
                    label = "回家清单等待时长",
                    value = current.homeArrivalWaitMinutes,
                    unitLabel = "分钟",
                    type = ValueType.MINUTES,
                    onEdit = openEditor,
                ) { value ->
                    repository.updateSettings { it.copy(homeArrivalWaitMinutes = value) }
                }
            }
            item {
                DurationRow(
                    label = "位置防抖时长",
                    value = current.locationDebounceMinutes,
                    unitLabel = "分钟",
                    type = ValueType.MINUTES,
                    onEdit = openEditor,
                ) { value ->
                    repository.updateSettings { it.copy(locationDebounceMinutes = value) }
                }
            }
            item {
                DurationRow(
                    label = "WiFi 防抖时长",
                    value = current.wifiDebounceSeconds,
                    unitLabel = "秒",
                    type = ValueType.SECONDS,
                    onEdit = openEditor,
                ) { value ->
                    repository.updateSettings { it.copy(wifiDebounceSeconds = value) }
                }
            }
            item {
                DurationRow(
                    label = "静置防抖时长",
                    value = current.stillnessDebounceMinutes,
                    unitLabel = "分钟",
                    type = ValueType.MINUTES,
                    onEdit = openEditor,
                ) { value ->
                    repository.updateSettings { it.copy(stillnessDebounceMinutes = value) }
                }
            }

            item { SectionHeader("通知") }
            item {
                // 规格文档第 3.4 节：日程标题包含这些关键词之一时视为行程事件。
                ValueRow(label = "行程关键词", value = parseKeywords(current.tripKeywords).joinToString("、")) { editingKeywords = true }
            }
            item {
                ToggleRow("延迟投递", current.delayedDelivery) { enabled ->
                    repository.updateSettings { it.copy(delayedDelivery = enabled) }
                }
            }
            item {
                ToggleRow("静默运行", current.quietRun) { enabled -> repository.setQuietRun(enabled) }
            }
            item {
                TestNotificationRow(onSend = { contextId, title ->
                    reminderRepository.remind(contextId, title, reason = "手动测试", delay = false)
                })
            }

            item { SectionHeader("情境适用星期与开关") }
            builtInChecklists.forEach { checklist ->
                item(key = "setting_${checklist.contextId}") {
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
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    editing?.let { target ->
        ValueDialog(
            title = target.title,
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
            initial = settings?.tripKeywords ?: DEFAULT_TRIP_KEYWORDS,
            onDismiss = { editingKeywords = false },
            onConfirm = { value ->
                repository.updateSettings { it.copy(tripKeywords = value.trim()) }
                editingKeywords = false
            },
        )
    }
}
