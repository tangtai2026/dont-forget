package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.delivery.AppNotifications

/** 首页：显示应用名、八个内置情境和用户新建的情境，点击情境进入它的清单。 */
@Composable
fun HomeScreen(
    onOpenChecklist: (contextId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenJudgments: () -> Unit,
) {
    val repository = (LocalContext.current.applicationContext as DontForgetApp).checklistRepository
    val contexts by repository.observeContexts()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var showCreate by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 每次回到前台时重新检查，用户从系统设置返回后提示会跟着更新。
    var notificationsEnabled by remember { mutableStateOf(AppNotifications.areEnabled(context)) }
    LifecycleResumeEffect(Unit) {
        notificationsEnabled = AppNotifications.areEnabled(context)
        onPauseOrDispose { }
    }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Dont Forget",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp),
            )
            TextButton(onClick = onOpenJudgments) { Text(text = "判断记录") }
            TextButton(onClick = onOpenSettings) { Text(text = "设置") }
        }
        if (!notificationsEnabled) {
            Text(
                text = "没有通知权限，清单提醒无法显示。请在系统设置中允许 Dont Forget 发送通知。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        LazyColumn {
            items(contexts, key = { it.contextId }) { context ->
                Text(
                    text = context.title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChecklist(context.contextId) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            item(key = "create_context") {
                TextButton(
                    onClick = { showCreate = true },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) { Text(text = "新建情境") }
            }
        }
    }

    // 自定义情境只能手动打开，不会被自动触发。新建后直接进入它的清单，可以接着添加清单项。
    if (showCreate) {
        TextInputDialog(
            title = "新建情境",
            initial = "",
            onDismiss = { showCreate = false },
            onConfirm = { title ->
                showCreate = false
                onOpenChecklist(repository.createContext(title))
            },
        )
    }
}
