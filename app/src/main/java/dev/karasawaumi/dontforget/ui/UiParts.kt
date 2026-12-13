package dev.karasawaumi.dontforget.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.karasawaumi.dontforget.checklist.ContextIds
import dev.karasawaumi.dontforget.logic.dayStart
import dev.karasawaumi.dontforget.ui.theme.LocalExtraColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** 一张白色圆角卡片，没有阴影。containerColor 用于换成别的底色，例如权限提示的浅陶土色。 */
@Composable
internal fun AppCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = containerColor) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** 白色圆形图标按钮。label 是给读屏工具听的说明。 */
@Composable
internal fun CircleIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    // 外面留出 48 的点击区域，里面才是 40 的白色圆。
    Box(modifier = Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** 子页面的顶栏：左边返回，中间标题，右边可以放一个操作。 */
@Composable
internal fun TopBar(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(icon = IconBack, label = "返回", onClick = onBack)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.width(52.dp), contentAlignment = Alignment.CenterEnd) { action?.invoke() }
    }
}

/** 一行胶囊标签，例如“通知已开启”。 */
@Composable
internal fun Pill(text: String, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
        Row(
            modifier = modifier.padding(start = 12.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(7.dp).background(primary, CircleShape))
            Text(text = text, style = MaterialTheme.typography.labelMedium, color = primary)
        }
    }
}

/** 小标题一行：左边标题，右边可以放一句补充说明。 */
@Composable
internal fun SectionHead(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(text = trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 墨绿实心的胶囊按钮。 */
@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        contentPadding = if (small) PaddingValues(horizontal = 14.dp, vertical = 7.dp) else ButtonDefaults.ContentPadding,
    ) { Text(text = text, style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge) }
}

/** 浅绿底的胶囊按钮，用于次要操作。neutral 为真时用页面底色，例如“记录当前 WiFi”。 */
@Composable
internal fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, neutral: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (neutral) scheme.background else scheme.primaryContainer,
            contentColor = if (neutral) scheme.onBackground else scheme.primary,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(text = text, style = MaterialTheme.typography.labelMedium) }
}

/** 墨绿文字的按钮，例如“修改”“新增清单项”。 */
@Composable
internal fun AccentText(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = primary,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

/** 陶土色文字的按钮，用于删除。 */
@Composable
internal fun DangerText(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val warn = MaterialTheme.colorScheme.error
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = warn,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

/** 开关的样子：48×28 的圆角轨道和白色圆点。只负责显示，点击由所在的行处理。 */
@Composable
internal fun AppSwitch(checked: Boolean) {
    val position by animateFloatAsState(if (checked) 1f else 0f, label = "switch")
    val track = if (checked) MaterialTheme.colorScheme.primary else LocalExtraColors.current.offTrack
    Box(
        modifier = Modifier.size(48.dp, 28.dp).background(track, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = 3.dp + (20 * position).dp).size(22.dp).background(Color.White, CircleShape))
    }
}

/** 一条设置行：左边名称和说明，右边是当前值（可点）或开关。 */
@Composable
internal fun SettingRow(
    title: String,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 13.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        trailing()
    }
}

/** 设置行右侧可修改的值。 */
@Composable
internal fun EditableValue(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
}

/** 输入框：页面底色的圆角框，没有边框。 */
@Composable
internal fun AppField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    number: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val focusRequester = remember { FocusRequester() }
    // 打开后稍等面板或对话框的动画，再把焦点交给输入框，键盘才会弹出。
    LaunchedEffect(Unit) {
        delay(150)
        focusRequester.requestFocus()
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(MaterialTheme.colorScheme.background, MaterialTheme.shapes.small)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.text.isEmpty() && hint != null) {
            Text(text = hint, style = fieldStyle, color = LocalExtraColors.current.text3)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = fieldStyle.copy(color = MaterialTheme.colorScheme.onBackground),
            cursorBrush = SolidColor(primary),
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        )
    }
}

private val fieldStyle = androidx.compose.ui.text.TextStyle(
    fontSize = 20.sp,
    lineHeight = 26.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.8.sp,
)

/** 可以折叠的卡片标题行，右边的箭头随展开状态旋转。 */
@Composable
internal fun ExpandHeader(title: String, expanded: Boolean, onToggle: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onToggle).height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = IconChevron,
            contentDescription = null,
            tint = LocalExtraColors.current.text3,
            modifier = Modifier.size(16.dp).rotate(if (expanded) 0f else -90f),
        )
    }
}

/** 虚线圆角边框，用于“新建情境”卡片。 */
internal fun Modifier.dashedBorder(color: Color): Modifier = drawWithCache {
    val stroke = Stroke(
        width = 1.5.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
    )
    val radius = 20.dp.toPx()
    val outline = RoundRect(0.5f * stroke.width, 0.5f * stroke.width, size.width - 0.5f * stroke.width, size.height - 0.5f * stroke.width, CornerRadius(radius))
    val path = Path().apply { addRoundRect(outline) }
    onDrawWithContent {
        drawContent()
        drawPath(path, color, style = stroke)
    }
}

/** 情境的一句话说明：什么时候提醒。用户新建的情境只能手动打开。 */
internal fun contextHint(contextId: String): String = when (contextId) {
    ContextIds.WAKE -> "起床后第一次解锁"
    ContextIds.LEAVE_HOME -> "离开家时"
    ContextIds.ARRIVE_OFFICE -> "到达公司时"
    ContextIds.LEAVE_OFFICE -> "离开公司时"
    ContextIds.ARRIVE_HOME -> "到家时"
    ContextIds.BEDTIME -> "睡前手机静置时"
    ContextIds.TRIP -> "日程里有行程时"
    ContextIds.DESTINATION -> "到达外地时"
    else -> "手动打开"
}

private val clock = SimpleDateFormat("HH:mm", Locale.CHINA)
private val dayNumber = SimpleDateFormat("M月d日", Locale.CHINA)
private val weekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val dateAndWeekday = SimpleDateFormat("M月d日", Locale.CHINA)

/** 首页日期那一行，例如“12月13日 周日”。 */
internal fun homeDate(at: Long): String {
    // Calendar 的星期从周日（1）开始数，列表从周一开始，所以先加 5 再对 7 取余。
    val weekday = java.util.Calendar.getInstance().apply { timeInMillis = at }.get(java.util.Calendar.DAY_OF_WEEK)
    return "${dateAndWeekday.format(Date(at))} ${weekdays[(weekday + 5) % 7]}"
}

/** 判断记录分组的日期标题：今天、昨天，或者“M月d日”。 */
internal fun dayLabel(at: Long, now: Long): String {
    val start = dayStart(at)
    return when (start) {
        dayStart(now) -> "今天"
        dayStart(now - 24 * 60 * 60 * 1000L) -> "昨天"
        else -> dayNumber.format(Date(at))
    }
}

/** 时刻写成 HH:mm。 */
internal fun timeText(at: Long): String = clock.format(Date(at))
