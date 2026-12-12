package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.checklist.ContextIds

/**
 * “发送测试通知”：先选择一个情境，点击后立即发出这个情境的一轮提醒。
 * 点击“测试情境”一行轮流切换情境。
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

    Column(modifier = Modifier.fillMaxWidth()) {
        if (contexts.isNotEmpty()) {
            val selected = contexts[index]
            ValueRow(label = "测试情境", value = selected.title) {
                selectedIndex = (index + 1) % contexts.size
            }
        }
        TextButton(
            onClick = { contexts.getOrNull(index)?.let { onSend(it.contextId, it.title) } },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(text = "发送测试通知") }
    }
}
