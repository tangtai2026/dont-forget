package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.checklist.ContextIds

/**
 * “发送测试通知”：点这一行（或右边的“发送”）立即发出所选情境的一轮提醒。
 * 点“情境：…”这一行轮流切换情境。
 */
@Composable
internal fun TestNotificationRow(onSend: (contextId: String, title: String) -> Unit) {
    val contexts by (LocalContext.current.applicationContext as DontForgetApp).checklistRepository
        .observeContexts()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedIndex by rememberSaveable { mutableStateOf(-1) }
    // 默认选择“出门”。
    val index = when {
        selectedIndex >= 0 && selectedIndex < contexts.size -> selectedIndex
        else -> contexts.indexOfFirst { it.contextId == ContextIds.LEAVE_HOME }.coerceAtLeast(0)
    }
    if (contexts.isEmpty()) return
    val selected = contexts[index]
    val scheme = MaterialTheme.colorScheme
    val send: () -> Unit = { onSend(selected.contextId, selected.title) }

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = send)
                .padding(top = 13.dp, bottom = 13.dp, end = 12.dp),
        ) {
            Text(text = "发送测试通知", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "情境：${selected.title}（点这里更换）",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.clickable { selectedIndex = (index + 1) % contexts.size },
            )
        }
        Spacer(modifier = Modifier.padding(2.dp))
        SoftButton(text = "发送", onClick = send)
    }
}
