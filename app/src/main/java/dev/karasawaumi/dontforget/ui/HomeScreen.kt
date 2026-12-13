package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.delivery.AppNotifications
import dev.karasawaumi.dontforget.data.ContextEntity
import dev.karasawaumi.dontforget.data.SettingsEntity
import dev.karasawaumi.dontforget.logic.canDetectStillness
import dev.karasawaumi.dontforget.logic.hasActivityRecognitionPermission
import dev.karasawaumi.dontforget.logic.hasBackgroundLocationPermission
import dev.karasawaumi.dontforget.ui.theme.LocalExtraColors

/** 一项还没有开启的权限：名称、它的用处，以及点了“授权”之后要做的事。 */
private data class PermissionHint(val title: String, val reason: String, val onRequest: (() -> Unit)?)

/**
 * 首页：顶栏下面是状态、权限提示和“今天的判断”，再往下是两列的情境卡片，点击情境进入它的清单。
 */
@Composable
fun HomeScreen(
    onOpenChecklist: (contextId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenJudgments: () -> Unit,
    onRequestActivityPermission: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val application = LocalContext.current.applicationContext as DontForgetApp
    val repository = application.checklistRepository
    val contexts by repository.observeContexts()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by application.settingsRepository.observeSettings()
        .collectAsStateWithLifecycle(initialValue = SettingsEntity())
    val contextSettings by application.settingsRepository.observeContextSettings()
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    var showCreate by rememberSaveable { mutableStateOf(false) }
    // 权限提示默认只显示一行，点开后才列出每一项。
    var showPermissions by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    // 每次回到前台时重新检查，用户从系统设置返回后提示会跟着更新。
    var notificationsEnabled by remember { mutableStateOf(AppNotifications.areEnabled(context)) }
    var stillnessDetectable by remember { mutableStateOf(canDetectStillness(context)) }
    var backgroundLocationGranted by remember { mutableStateOf(hasBackgroundLocationPermission(context)) }
    var calendarGranted by remember { mutableStateOf(application.calendarRepository.hasPermission()) }
    LifecycleResumeEffect(Unit) {
        notificationsEnabled = AppNotifications.areEnabled(context)
        stillnessDetectable = canDetectStillness(context)
        backgroundLocationGranted = hasBackgroundLocationPermission(context)
        calendarGranted = application.calendarRepository.hasPermission()
        onPauseOrDispose { }
    }

    val missing = buildList {
        if (!notificationsEnabled) {
            add(PermissionHint("通知", "用于显示清单提醒，请在系统设置中允许", onOpenNotificationSettings))
        }
        // 规格文档第 4.3 节：没有身体活动权限时，睡前情境改为在准备睡觉时间提醒。
        if (!hasActivityRecognitionPermission(context)) {
            add(PermissionHint("身体活动", "用于判断手机是否静置，建议开启", onRequestActivityPermission))
        } else if (!stillnessDetectable) {
            // 有权限但设备上没有可用的 Google Play 服务时，同样改为在准备睡觉时间提醒。这一项无法授权，不显示“授权”按钮。
            add(PermissionHint("身体活动", "这台设备没有可用的 Google Play 服务，无法判断手机是否静置。睡前清单改为在准备睡觉时间提醒", null))
        }
        // 规格文档第 4.3 节：没有后台位置权限时，离开家无法判断，出门清单改为按出门兜底时间提醒。
        if (!backgroundLocationGranted) {
            add(PermissionHint("后台位置", "用于判断离开家和到达公司，建议开启", onRequestLocationPermission))
        }
        // 规格文档第 4.3 节：没有日历权限时，行程情境只能手动打开；起床清单也不显示当天日程。
        if (!calendarGranted) {
            add(PermissionHint("日历", "用于判断出远门，并在起床清单里显示当天日程", onRequestCalendarPermission))
        }
    }
    // 用户新建的情境没有开关，始终算作开启。
    val enabledCount = contexts.count { contextSettings[it.contextId]?.enabled ?: true }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val now = System.currentTimeMillis()
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = homeDate(now),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(text = "今天要记得", style = MaterialTheme.typography.headlineMedium)
            }
            CircleIconButton(icon = IconRecords, label = "判断记录", onClick = onOpenJudgments)
            Spacer(modifier = Modifier.width(10.dp))
            CircleIconButton(icon = IconSettings, label = "设置", onClick = onOpenSettings)
        }
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            item(key = "status") {
                val startedAt = if (settings.quietRunStartAt == 0L) System.currentTimeMillis() else settings.quietRunStartAt
                val day = (System.currentTimeMillis() - startedAt) / (24 * 60 * 60 * 1000L) + 1
                Pill(
                    text = when {
                        settings.quietRun -> "静默运行中 · 第 ${day.coerceIn(1, 7)} 天"
                        notificationsEnabled -> "通知已开启"
                        else -> "通知未开启"
                    },
                )
            }
            if (missing.isNotEmpty()) {
                item(key = "permissions") {
                    PermissionCard(
                        missing = missing,
                        expanded = showPermissions,
                        onToggle = { showPermissions = !showPermissions },
                    )
                }
            }
            // 规格文档第 8 节：静默运行期间显示今天的判断记录，期满后显示准确率。
            quietRunSection()
            item(key = "contexts_head") {
                SectionHead(title = "情境", trailing = "$enabledCount 个开启")
            }
            // 两张卡片一行，最后一张是“新建情境”。只有一张时占满一行。
            val cells: List<ContextEntity?> = contexts + listOf<ContextEntity?>(null)
            cells.chunked(2).forEachIndexed { index, pair ->
                item(key = "context_row_$index") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { cell ->
                            Box(modifier = Modifier.weight(1f)) {
                                if (cell == null) {
                                    AddContextCard(onClick = { showCreate = true })
                                } else {
                                    ContextCard(
                                        title = cell.title,
                                        hint = contextHint(cell.contextId),
                                        enabled = contextSettings[cell.contextId]?.enabled ?: true,
                                        onClick = { onOpenChecklist(cell.contextId) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 自定义情境只能手动打开，不会被自动触发。新建后直接进入它的清单，可以接着添加清单项。
    if (showCreate) {
        TextInputDialog(
            title = "新建情境",
            message = "给这个情境起个名字，例如“健身”。",
            initial = "",
            hint = "情境名称",
            onDismiss = { showCreate = false },
            onConfirm = { title ->
                showCreate = false
                onOpenChecklist(repository.createContext(title))
            },
        )
    }
}

/** 情境卡片：名称、一句话说明，右上角的圆点表示开启（绿色）或关闭（灰色）。 */
@Composable
private fun ContextCard(title: String, hint: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val extra = LocalExtraColors.current
    val textColor = if (enabled) scheme.onSurface else extra.text3
    Box {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (enabled) scheme.surface else extra.offCard,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(start = 14.dp, top = 16.dp, end = 14.dp, bottom = 14.dp)
                    .heightIn(min = 104.dp),
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = textColor)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) scheme.onSurfaceVariant else extra.text3,
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(8.dp)
                .background(if (enabled) scheme.primary else extra.offTrack, CircleShape),
        )
    }
}

/** 列表最后的虚线卡片：新建情境。 */
@Composable
private fun AddContextCard(onClick: () -> Unit) {
    val extra = LocalExtraColors.current
    Surface(shape = MaterialTheme.shapes.medium, color = Color.Transparent) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .dashedBorder(extra.dash)
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onClick)
                .semantics { contentDescription = "新建情境" }
                .heightIn(min = 104.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = IconAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "新建情境", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 权限提示：收起时只有一行和“授权”按钮，点开后列出每一项权限和它各自的“授权”。 */
@Composable
private fun PermissionCard(missing: List<PermissionHint>, expanded: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AppCard(
        modifier = Modifier.padding(top = 14.dp).fillMaxWidth(),
        containerColor = scheme.errorContainer,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.small, color = scheme.surface) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(imageVector = IconHome, contentDescription = null, tint = scheme.error, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                // 这张卡片是浅陶土色底，卡片自带的文字颜色是陶土色，标题仍然用正文颜色。
                Text(
                    text = "还有 ${missing.size} 项权限没有开启",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onBackground,
                )
                Text(
                    text = "开启后提醒会更准时",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            SoftButton(text = if (expanded) "收起" else "授权", onClick = onToggle)
        }
        if (expanded) {
            missing.forEach { permission ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = permission.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onBackground,
                        )
                        Text(text = permission.reason, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    // 无法通过授权解决的事项不显示“授权”按钮。
                    permission.onRequest?.let { SoftButton(text = "授权", onClick = it) }
                }
            }
        }
    }
}
