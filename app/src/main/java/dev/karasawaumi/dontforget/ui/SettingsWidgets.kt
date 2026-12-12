package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.karasawaumi.dontforget.data.ContextSettingEntity
import dev.karasawaumi.dontforget.data.appliesOn

private val weekDayLabels = listOf("一", "二", "三", "四", "五", "六", "日")
private val weekDayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 把“从 0 点起的分钟数”写成 HH:mm。 */
internal fun formatTime(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

/** 解析 HH:mm 或 HHmm 形式的时刻，格式不正确时返回 null。 */
internal fun parseTime(text: String): Int? {
    val digits = text.filter { it.isDigit() }
    if (digits.length !in 3..4) return null
    val hour = digits.padStart(4, '0').substring(0, 2).toInt()
    val minute = digits.padStart(4, '0').substring(2).toInt()
    if (hour > 23 || minute > 59) return null
    return hour * 60 + minute
}

/** 可以用键盘输入的三类数值。max 是允许的最大值，hint 是格式要求的说明。 */
internal enum class ValueType(val max: Int, val hint: String) {
    /** 一天中的时刻。 */
    TIME(max = 24 * 60 - 1, hint = "格式为 HH:mm"),

    /** 以分钟计的时长。 */
    MINUTES(max = 24 * 60, hint = "0 到 1440 之间的整数"),

    /** 以秒计的时长。 */
    SECONDS(max = 60 * 60, hint = "0 到 3600 之间的整数"),

    /** 地点的范围半径，单位是米。 */
    METERS(max = 5000, hint = "10 到 5000 之间的整数"),
}

/** 请求打开一个编辑对话框：标题、数值类型、确认后的处理。 */
internal typealias EditRequest = (title: String, type: ValueType, onConfirm: (Int) -> Unit) -> Unit

@Composable
internal fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/** 一行设置：左边是名称，右边是当前值。点击后进入编辑；onClick 为 null 时这一行不能编辑。 */
@Composable
internal fun ValueRow(label: String, value: String, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = if (onClick != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/** 一行时刻设置。 */
@Composable
internal fun TimeRow(
    label: String,
    minutes: Int,
    onEdit: EditRequest,
    onSave: (Int) -> Unit,
) {
    ValueRow(label = label, value = formatTime(minutes)) {
        onEdit(label, ValueType.TIME, onSave)
    }
}

/** 一行时长设置。 */
@Composable
internal fun DurationRow(
    label: String,
    value: Int,
    unitLabel: String,
    type: ValueType,
    onEdit: EditRequest,
    onSave: (Int) -> Unit,
) {
    ValueRow(label = label, value = "$value $unitLabel") {
        onEdit(label, type, onSave)
    }
}

/** 午休时段：显示开始和结束时刻，点击任一时刻进入编辑。 */
@Composable
internal fun LunchRangeRow(
    start: Int,
    end: Int,
    onEdit: EditRequest,
    onStartSave: (Int) -> Unit,
    onEndSave: (Int) -> Unit,
) {
    val valueStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.primary)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "午休时段",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatTime(start),
            style = valueStyle,
            modifier = Modifier.clickable { onEdit("午休时段开始", ValueType.TIME, onStartSave) },
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = "到", style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatTime(end),
            style = valueStyle,
            modifier = Modifier.clickable { onEdit("午休时段结束", ValueType.TIME, onEndSave) },
        )
    }
}

/** 一行开关设置：点击整行切换，右侧显示开关的状态。 */
@Composable
internal fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            // 把名称和开关状态放在同一个可访问性节点上。
            .clearAndSetSemantics {
                text = AnnotatedString(label)
                role = Role.Switch
                toggleableState = ToggleableState(checked)
                onClick { onCheckedChange(!checked); true }
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** 一个情境的开关和适用星期。 */
@Composable
internal fun ContextSettingCard(
    title: String,
    setting: ContextSettingEntity,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleDay: (dayIndex: Int, applies: Boolean) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        ToggleRow(label = title, checked = setting.enabled, onCheckedChange = onToggleEnabled)
        Text(
            text = "适用星期",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            weekDayLabels.forEachIndexed { dayIndex, dayLabel ->
                val applies = setting.appliesOn(dayIndex)
                FilterChip(
                    selected = applies,
                    onClick = { onToggleDay(dayIndex, !applies) },
                    label = { Text(text = dayLabel) },
                    modifier = Modifier
                        // 读屏工具和验收脚本读到的是“情境名加星期几”。
                        .clearAndSetSemantics {
                            text = AnnotatedString("$title ${weekDayNames[dayIndex]}")
                            role = Role.Checkbox
                            toggleableState = ToggleableState(applies)
                            onClick { onToggleDay(dayIndex, !applies); true }
                        },
                )
            }
        }
    }
}

/** 用键盘输入一个数值的对话框。输入符合要求时点“确定”生效。 */
@Composable
internal fun ValueDialog(
    title: String,
    type: ValueType,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    // 对话框一打开就让输入框获得焦点，键盘输入直接进入输入框。
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.focusRequester(focusRequester),
                )
                if (showError) {
                    Text(
                        text = "输入不符合要求：${type.hint}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val value = when (type) {
                    ValueType.TIME -> parseTime(text)
                    ValueType.MINUTES, ValueType.SECONDS ->
                        text.trim().toIntOrNull()?.takeIf { it in 0..type.max }
                    ValueType.METERS ->
                        text.trim().toIntOrNull()?.takeIf { it in 10..type.max }
                }
                if (value == null) showError = true else onConfirm(value)
            }) { Text(text = "确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "取消") }
        },
    )
}
