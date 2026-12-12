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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.ui.ChecklistScreen
import dev.karasawaumi.dontforget.ui.HomeScreen
import dev.karasawaumi.dontforget.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface {
                    // 当前打开的情境编号，为空时显示首页。
                    var openedContextId by rememberSaveable { mutableStateOf<String?>(null) }
                    // 是否显示设置页。设置页和清单页不会同时打开。
                    var showSettings by rememberSaveable { mutableStateOf(false) }
                    val contexts by (applicationContext as DontForgetApp).checklistRepository.observeContexts()
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val opened = contexts.firstOrNull { it.contextId == openedContextId }

                    BackHandler(enabled = opened != null || showSettings) {
                        openedContextId = null
                        showSettings = false
                    }

                    when {
                        opened != null -> ChecklistScreen(
                            contextId = opened.contextId,
                            title = opened.title,
                            onBack = { openedContextId = null },
                        )

                        showSettings -> SettingsScreen(onBack = { showSettings = false })

                        else -> HomeScreen(
                            onOpenChecklist = { openedContextId = it },
                            onOpenSettings = { showSettings = true },
                        )
                    }
                }
            }
        }
    }
}
