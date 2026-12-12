package dev.karasawaumi.dontforget.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
    return value.takeIf { it.isFinite() && kotlin.math.abs(it) <= limit }
}

/**
 * 一个地点的设置：位置、纬度、经度、范围半径、WiFi，以及“使用当前位置”“记录当前连接的 WiFi”。
 * 没有位置权限时显示提示，纬度和经度仍然可以手动输入。
 */
@Composable
internal fun PlaceCard(placeId: String, title: String, onEdit: EditRequest) {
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
        else message = "没有位置权限，无法使用当前位置。可以手动输入纬度和经度。"
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
        val recorded = place?.lat != null && place.lon != null
        ValueRow(
            label = "位置",
            value = if (recorded) "${formatCoordinate(place.lat)}, ${formatCoordinate(place.lon)}" else "未设置",
            onClick = null,
        )
        ValueRow(
            label = "纬度",
            value = place?.lat?.let(::formatCoordinate) ?: "未设置",
        ) { editingLatitude = true }
        ValueRow(
            label = "经度",
            value = place?.lon?.let(::formatCoordinate) ?: "未设置",
        ) { editingLatitude = false }
        ValueRow(label = "范围半径", value = "${place?.radiusMeters ?: PlaceEntity.DEFAULT_RADIUS_METERS} 米") {
            onEdit("$title 的范围半径", ValueType.METERS) { radius ->
                repository.update(placeId) { it.copy(radiusMeters = radius) }
            }
        }
        ValueRow(label = "WiFi", value = place?.wifiSsid ?: "未设置", onClick = null)
        TextButton(
            onClick = {
                val ssid = repository.currentWifiSsid()
                if (ssid == null) {
                    message = "没有读取到当前连接的 WiFi，没有保存。请确认已经连接 WiFi 并且开启了定位后重试。"
                } else {
                    repository.update(placeId) { it.copy(wifiSsid = ssid) }
                    message = "已记录当前连接的 WiFi：$ssid"
                }
            },
            modifier = Modifier.padding(start = 8.dp),
        ) { Text(text = "记录当前连接的 WiFi") }
        if (place?.wifiSsid != null) {
            TextButton(
                onClick = { repository.update(placeId) { it.copy(wifiSsid = null) } },
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(text = "清除 WiFi") }
        }
        TextButton(
            onClick = {
                if (hasPermission) {
                    useCurrentLocation()
                } else {
                    permissionLauncher.launch(locationPermissions)
                }
            },
            modifier = Modifier.padding(start = 8.dp),
        ) { Text(text = "使用当前位置") }
        if (!hasPermission) {
            Text(
                text = "没有位置权限，无法使用当前位置。可以手动输入纬度和经度。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        message?.let {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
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
    val focusRequester = remember { FocusRequester() }
    val range = if (isLatitude) "-90 到 90" else "-180 到 180"

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    modifier = Modifier.focusRequester(focusRequester),
                )
                if (showError) {
                    Text(
                        text = "请输入 $range 之间的数字",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val value = parseCoordinate(value.text, isLatitude)
                if (value == null) showError = true else onConfirm(value)
            }) { Text(text = "确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "取消") }
        },
    )
}
