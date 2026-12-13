package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.karasawaumi.dontforget.data.ContextSettingEntity
import dev.karasawaumi.dontforget.data.appliesOn
import dev.karasawaumi.dontforget.ui.theme.LocalExtraColors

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

/** 可以用键盘输入的四类数值。max 是允许的最大值，hint 是格式要求的说明，example 是给用户看的示例。 */
internal enum class ValueType(val max: Int, val hint: String, val example: String) {
    /** 一天中的时刻。 */
    TIME(max = 24 * 60 - 1, hint = "格式为 HH:mm", example = "06:30"),

    /** 以分钟计的时长。 */
    MINUTES(max = 24 * 60, hint = "0 到 1440 之间的整数", example = "10"),

    /** 以秒计的时长。 */
    SECONDS(max = 60 * 60, hint = "0 到 3600 之间的整数", example = "30"),

    /** 地点的范围半径，单位是米。 */
    METERS(max = 5000, hint = "10 到 5000 之间的整数", example = "200"),
}

/** 按类型解析输入，不符合要求时返回 null。 */
internal fun parseValue(type: ValueType, text: String): Int? = when (type) {
    ValueType.TIME -> parseTime(text)
    ValueType.MINUTES, ValueType.SECONDS -> text.trim().toIntOrNull()?.takeIf { it in 0..type.max }
    ValueType.METERS -> text.trim().toIntOrNull()?.takeIf { it in 10..type.max }
}

/** 请求打开一个编辑面板：标题、这一项的说明、数值类型、确认后的处理。 */
internal typealias EditRequest = (title: String, description: String, type: ValueType, onConfirm: (Int) -> Unit) -> Unit

/** 设置页的一组：卡片标题可以点击折叠，展开时显示组里的内容。 */
@Composable
internal fun SettingsGroup(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppCard(contentPadding = PaddingValues(horizontal = 16.dp)) {
        ExpandHeader(title = title, expanded = expanded, onToggle = onToggle)
        if (expanded) {
            Column(modifier = Modifier.padding(bottom = 6.dp), content = content)
        }
    }
}

/** 组里的一行之间的分隔线。 */
@Composable
internal fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** 一行设置：左边名称，右边是当前值。点击后进入编辑；onClick 为空时这一行不能编辑。 */
@Composable
internal fun ValueRow(label: String, value: String, description: String? = null, onClick: (() -> Unit)? = null) {
    SettingRow(title = label, description = description, onClick = onClick) {
        // 值太长时（例如行程关键词）只显示一行，把宽度让给名称。
        Box(modifier = Modifier.widthIn(max = 170.dp), contentAlignment = Alignment.CenterEnd) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (onClick != null) FontWeight.SemiBold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 一行时刻设置。 */
@Composable
internal fun TimeRow(label: String, description: String, minutes: Int, onEdit: EditRequest, onSave: (Int) -> Unit) {
    ValueRow(label = label, value = formatTime(minutes), description = description) {
        onEdit(label, description, ValueType.TIME, onSave)
    }
}
/** 一行时长设置。 */
@Composable
internal fun DurationRow(
    label: String,
    description: String,
    value: Int,
    unitLabel: String,
    type: ValueType,
    onEdit: EditRequest,
    onSave: (Int) -> Unit,
) {
    ValueRow(label = label, value = "$value $unitLabel", description = description) {
        onEdit(label, description, type, onSave)
    }
}

/** 午休时段：显示开始和结束时刻，点击任一时刻进入编辑。 */
@Composable
internal fun LunchRangeRow(
    start: Int,
    end: Int,
    description: String,
    onEdit: EditRequest,
    onStartSave: (Int) -> Unit,
    onEndSave: (Int) -> Unit,
) {
    SettingRow(title = "午休时段", description = description) {
        TimeValue(text = formatTime(start)) { onEdit("午休时段开始", description, ValueType.TIME, onStartSave) }
        Text(
            text = "到",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        TimeValue(text = formatTime(end)) { onEdit("午休时段结束", description, ValueType.TIME, onEndSave) }
    }
}

/** 可以点击修改的时刻。 */
@Composable
private fun TimeValue(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
    )
}

/** 一行开关设置：点击整行切换，右侧显示开关的状态。 */
@Composable
internal fun ToggleRow(label: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            // 把名称和开关状态放在同一个可访问性节点上。
            .clearAndSetSemantics {
                text = AnnotatedString(if (description.isEmpty()) label else "$label，$description")
                role = Role.Switch
                toggleableState = ToggleableState(checked)
                onClick { onCheckedChange(!checked); true }
            }
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            if (description.isNotEmpty()) {
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(modifier = Modifier.size(12.dp))
        AppSwitch(checked = checked)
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
    ToggleRow(
        label = title,
        description = if (setting.enabled) "" else "已关闭",
        checked = setting.enabled,
        onCheckedChange = onToggleEnabled,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 10.dp)) {
        weekDayLabels.forEachIndexed { dayIndex, dayLabel ->
            val applies = setting.appliesOn(dayIndex)
            val scheme = MaterialTheme.colorScheme
            val extra = LocalExtraColors.current
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(if (applies) scheme.primary else scheme.surfaceContainerHigh, CircleShape)
                    // 读屏工具和验收脚本读到的是“情境名加星期几”。
                    .clearAndSetSemantics {
                        text = AnnotatedString("$title ${weekDayNames[dayIndex]}")
                        role = Role.Checkbox
                        toggleableState = ToggleableState(applies)
                        onClick { onToggleDay(dayIndex, !applies); true }
                    }
                    .clickable { onToggleDay(dayIndex, !applies) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = dayLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (applies) scheme.onPrimary else extra.text3,
                )
            }
        }
    }
}

/** 从底部弹出的编辑面板：上面是说明，下面是输入框和“取消”“保存”。输入符合要求时点“保存”生效。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ValueSheet(
    title: String,
    description: String,
    type: ValueType,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var value by remember { mutableStateOf(TextFieldValue()) }
    var showError by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp).imePadding()) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                // 说明以句号结尾时去掉，接上“请输入……”更通顺。
                text = "${description.trimEnd('。')}。请输入 ${type.example} 这样的数值。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(18.dp))
            AppField(value = value, onValueChange = { value = it; showError = false }, number = true, hint = type.example)
            if (showError) {
                Text(
                    text = "输入不符合要求：${type.hint}",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogSoftButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp))
                PrimaryButton(text = "保存", onClick = {
                    val parsed = parseValue(type, value.text)
                    if (parsed == null) showError = true else onConfirm(parsed)
                }, modifier = Modifier.weight(1f).height(48.dp))
            }
        }
    }
}
