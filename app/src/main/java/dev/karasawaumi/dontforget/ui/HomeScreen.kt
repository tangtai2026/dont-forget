package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 八个情境的名称，顺序与规格文档第 6.2 节一致。 */
val contextNames = listOf(
    "起床",
    "出门",
    "到公司",
    "下班",
    "回家",
    "睡前",
    "出远门",
    "到达目的地",
)

/** 首页：显示应用名和八个情境的名称。 */
@Composable
fun HomeScreen() {
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Text(
            text = "Dont Forget",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(16.dp),
        )
        LazyColumn {
            items(contextNames) { name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}
