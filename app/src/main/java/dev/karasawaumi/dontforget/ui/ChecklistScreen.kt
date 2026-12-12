package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.data.ChecklistItemEntity

/** 清单页：显示一个情境的全部清单项，每项可以勾选和取消勾选。 */
@Composable
fun ChecklistScreen(contextId: String, title: String, onBack: () -> Unit) {
    val repository = (LocalContext.current.applicationContext as DontForgetApp).checklistRepository
    val items by repository.observeItems(contextId)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(text = "返回") }
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn {
            items(items, key = { it.id }) { item ->
                ChecklistItemRow(
                    item = item,
                    onToggle = { repository.toggle(item) },
                )
            }
        }
    }
}

@Composable
private fun ChecklistItemRow(item: ChecklistItemEntity, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 把整行作为勾选区域，点击文字和方框以外的位置也能切换。
            .toggleable(value = item.checked, role = Role.Checkbox, onValueChange = { onToggle() })
            // 把文字和勾选状态放在同一个可访问性节点上，读屏工具和验收脚本都能读到“某一项已勾选”。
            .clearAndSetSemantics {
                text = AnnotatedString(item.title)
                role = Role.Checkbox
                toggleableState = ToggleableState(item.checked)
                onClick { onToggle(); true }
            }
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = item.checked, onCheckedChange = null)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = item.title, style = MaterialTheme.typography.bodyLarge)
    }
}
