package dev.karasawaumi.dontforget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.karasawaumi.dontforget.checklist.builtInChecklists
import dev.karasawaumi.dontforget.ui.ChecklistScreen
import dev.karasawaumi.dontforget.ui.HomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface {
                    // 当前打开的情境编号，为空时显示首页。
                    var openedContextId by rememberSaveable { mutableStateOf<String?>(null) }
                    val opened = builtInChecklists.firstOrNull { it.contextId == openedContextId }

                    BackHandler(enabled = opened != null) { openedContextId = null }

                    if (opened == null) {
                        HomeScreen(onOpenChecklist = { openedContextId = it })
                    } else {
                        ChecklistScreen(
                            contextId = opened.contextId,
                            title = opened.title,
                            onBack = { openedContextId = null },
                        )
                    }
                }
            }
        }
    }
}
