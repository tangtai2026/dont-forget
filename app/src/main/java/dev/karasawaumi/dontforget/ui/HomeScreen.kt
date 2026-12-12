package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.karasawaumi.dontforget.checklist.builtInChecklists

/** 首页：显示应用名和八个情境的名称，点击情境进入它的清单。 */
@Composable
fun HomeScreen(onOpenChecklist: (contextId: String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Text(
            text = "Dont Forget",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(16.dp),
        )
        LazyColumn {
            items(builtInChecklists, key = { it.contextId }) { checklist ->
                Text(
                    text = checklist.title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChecklist(checklist.contextId) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}
