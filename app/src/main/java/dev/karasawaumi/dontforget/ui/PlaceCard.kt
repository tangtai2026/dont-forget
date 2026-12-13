package dev.karasawaumi.dontforget.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.data.PlaceEntity
import java.util.Locale
import kotlinx.coroutines.launch

private val locationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

private fun hasLocationPermission(context: Context): Boolean =
    locationPermissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

/** 经纬度写成六位小数。 */
internal fun formatCoordinate(value: Double): String = String.format(Locale.US, "%.6f", value)

/** 解析纬度或经度。isLatitude 为真时范围是 -90 到 90，否则是 -180 到 180。格式不正确时返回 null。 */
internal fun parseCoordinate(text: String, isLatitude: Boolean): Double? {
    val value = text.trim().toDoubleOrNull() ?: return null
    val limit = if (isLatitude) 90.0 else 180.0
    return value.takeIf { it.isFinite() && kotlin.math.abs(value) <= limit }
}

/**
 * “地点”组里的一个地点：位置摘要、范围半径、WiFi，以及“使用当前位置”“记录当前 WiFi”两个按钮。
 * 经纬度可以手动输入。没有位置权限时不能使用当前位置。
 */
@Composable
internal fun PlaceBlock(placeId: String, title: String, onEdit: EditRequest) {
    val context = LocalContext.current
    val repository = (context.applicationContext as DontForgetApp).placeRepository
    val places by repository.observePlaces().collectAsStateWithLifecycle(initialValue = emptyMap())
    val place = places[placeId]
    val coroutineScope = rememberCoroutineScope()
    var hasPermission by remember { mutableStateOf(hasLocationPermission(context)) }
    // 权限对话框关闭后回到前台时重新读取。另一个地点申请到权限后，这里也会更新。
    LifecycleResumeEffect(Unit) {
        hasPermission = hasLocationPermission(context)
        onPauseOrDispose { }
    }
    var message by remember { mutableStateOf<String?>(null) }
    // “手动填写经纬度”的菜单是否打开。
    var menuOpen by remember { mutableStateOf(false) }
    // 正在手动输入的字段：纬度、经度或都不是。
    var editingLatitude by remember { mutableStateOf<Boolean?>(null) }

    // 取手机的当前位置并保存。取不到时不保存，避免记下错误的位置。
    val useCurrentLocation: () -> Unit = {
        coroutineScope.launch {
            val location = repository.currentLocation()
            if (location == null) {
                message = "无法获取当前位置，没有保存。请确认已经开启定位后重试。"
            } else {
                repository.update(placeId) { it.copy(lat = location.latitude, lon = location.longitude) }
                message = "已记录当前位置。"
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        hasPermission = result.values.any { it }
        // 刚刚授权成功时，接着完成用户原本要做的记录位置。
        if (hasPermission) useCurrentLocation()
        else message = "没有位置权限，无法使用当前位置。可以手动填写经纬度。"
    }

    val recorded = place?.lat != null && place.lon != null
    val radius = place?.radiusMeters ?: PlaceEntity.DEFAULT_RADIUS_METERS
    val scheme = MaterialTheme.colorScheme
    val text2 = scheme.onSurfaceVariant
    val warn = scheme.error
    val meta = MaterialTheme.typography.bodySmall

    Column(modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.weight(1f))
            Text(text = if (recorded) "已设置" else "未设置", style = meta, color = if (recorded) text2 else warn)
        }
        Row(modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)) {
            Text(text = "范围内 ", style = meta, color = text2)
            Text(
                text = "$radius 米",
                style = meta,
                color = scheme.primary,
                modifier = Modifier
                    .clickable { onEdit("$title 的范围半径", "离这个地点多远以内算到达", ValueType.METERS) { value ->
                        repository.update(placeId) { it.copy(radiusMeters = value) }
                    } }
                    .padding(horizontal = 2.dp),
            )
            Text(text = " · WiFi：", style = meta, color = text2)
            val ssid = place?.wifiSsid
            if (ssid == null) {
                Text(text = "未设置", style = meta, color = warn)
            } else {
                // 点已记录的 WiFi 可以清除它。
                Text(
                    text = ssid,
                    style = meta,
                    color = scheme.primary,
                    modifier = Modifier
                        .clickable {
                            repository.update(placeId) { it.copy(wifiSsid = null) }
                            message = "已清除 WiFi。"
                        }
                        .padding(horizontal = 2.dp),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            SoftButton(text = "使用当前位置", onClick = {
                if (hasPermission) {
                    useCurrentLocation()
                } else {
                    permissionLauncher.launch(locationPermissions)
                }
            })
            Spacer(modifier = Modifier.width(10.dp))
            SoftButton(text = "记录当前 WiFi", onClick = {
                val ssid = repository.currentWifiSsid()
                if (ssid == null) {
                    message = "没有读取到当前连接的 WiFi，没有保存。请确认已经连接 WiFi 并且开启了定位后重试。"
                } else {
                    repository.update(placeId) { it.copy(wifiSsid = ssid) }
                    message = "已记录当前连接的 WiFi：$ssid"
                }
            }, neutral = true)
        }
        Row {
            Box {
                AccentText(
                    text = "手动填写经纬度",
                    onClick = { menuOpen = true },
                    modifier = Modifier.offset(x = -10.dp),
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(text = "纬度") }, onClick = { menuOpen = false; editingLatitude = true })
                    DropdownMenuItem(text = { Text(text = "经度") }, onClick = { menuOpen = false; editingLatitude = false })
                }
            }
        }
        if (!hasPermission) {
            Text(
                text = "没有位置权限，无法使用当前位置。可以手动填写经纬度。",
                style = meta,
                color = warn,
            )
        }
        message?.let {
            Text(text = it, style = meta, color = warn, modifier = Modifier.padding(top = 6.dp))
        }
    }

    val editing = editingLatitude
    if (editing != null) {
        CoordinateDialog(
            title = "$title 的${if (editing) "纬度" else "经度"}",
            initial = (if (editing) place?.lat else place?.lon)?.let(::formatCoordinate) ?: "",
            isLatitude = editing,
            onDismiss = { editingLatitude = null },
            onConfirm = { value ->
                repository.update(placeId) {
                    if (editing) it.copy(lat = value) else it.copy(lon = value)
                }
                editingLatitude = null
            },
        )
    }
}

/** 手动输入一个纬度或经度的对话框。数值超出范围时不能确定。 */
@Composable
private fun CoordinateDialog(
    title: String,
    initial: String,
    isLatitude: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    // 打开时已有的文字全部选中，直接输入就是替换，不会接在原数字的后面。
    var value by remember {
        mutableStateOf(TextFieldValue(initial, if (initial.isEmpty()) TextRange(0) else TextRange(0, initial.length)))
    }
    var showError by remember { mutableStateOf(false) }
    val range = if (isLatitude) "-90 到 90" else "-180 到 180"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column {
                Text(
                    text = "请输入 $range 之间的数字。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DialogFieldSpacer()
                AppField(value = value, onValueChange = { value = it; showError = false }, number = false)
                if (showError) {
                    Text(
                        text = "请输入 $range 之间的数字",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = parseCoordinate(value.text, isLatitude)
                if (parsed == null) showError = true else onConfirm(parsed)
            }) { Text(text = "确定") }
        },
        dismissButton = {
            DialogSoftButton(text = "取消", onClick = onDismiss)
        },
    )
}
