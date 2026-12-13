package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.data.Mark
import dev.karasawaumi.dontforget.data.SettingsEntity
import dev.karasawaumi.dontforget.logic.QuietRunRules
import dev.karasawaumi.dontforget.logic.dayStart
import kotlinx.coroutines.launch

/**
 * 首页的静默运行区域（规格文档第 8.2 节）。静默运行期间列出“今天的判断记录”，用户逐条标记“对”或“不对”；
 * 静默运行期结束后显示判断准确率，并让用户决定是否开启通知。静默运行关闭时不显示。
 */
@Composable
internal fun QuietRunSection() {
    val app = LocalContext.current.applicationContext as DontForgetApp
    val settings by app.settingsRepository.observeSettings()
        .collectAsStateWithLifecycle(initialValue = SettingsEntity())
    val records by app.database.eventRecordDao().observeJudgments()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val coroutineScope = rememberCoroutineScope()
    if (!settings.quietRun) return

    val now = System.currentTimeMillis()
    // 期限按开始时刻计算。还没有写入开始时刻时（应用刚启动）按现在算。
    val startedAt = if (settings.quietRunStartAt == 0L) now else settings.quietRunStartAt
    val ended = QuietRunRules.periodEnded(true, startedAt, now)
    val today = records.filter { it.at >= dayStart(now) }
    val accuracy = QuietRunRules.accuracy(records.map { it.mark })

    Column(modifier = Modifier.fillMaxWidth()) {
        if (!ended) {
            Text(
                text = "今天的判断记录",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (today.isEmpty()) {
                Text(
                    text = "静默运行中，只记录判断，不发送通知。今天还没有判断记录。",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            today.forEach { record ->
                JudgmentRow(
                    record = record,
                    onMark = { mark ->
                        coroutineScope.launch { app.database.eventRecordDao().mark(record.id, mark) }
                    },
                )
            }
        }
        // 有标记之后随时显示准确率，静默运行期结束后再提示用户决定是否开启通知。
        val marked = records.count { it.mark != null }
        val correct = records.count { it.mark == Mark.CORRECT }
        if (accuracy != null) {
            Text(
                text = "判断准确率：${percent(accuracy)}（已标记 $marked 条，其中 $correct 条标记为对）。" +
                    if (ended) "" else "建议的门槛是准确率达到 ${percent(QuietRunRules.RECOMMENDED_ACCURACY)}。",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (ended) {
            Text(
                text = if (accuracy == null) {
                    "静默运行已满 ${QuietRunRules.DURATION_DAYS} 天。还没有标记判断记录，标记后这里显示判断准确率。"
                } else {
                    "静默运行已满 ${QuietRunRules.DURATION_DAYS} 天。"
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                text = if (accuracy != null && accuracy >= QuietRunRules.RECOMMENDED_ACCURACY) {
                    "准确率已达到 ${percent(QuietRunRules.RECOMMENDED_ACCURACY)}，建议开启通知。"
                } else {
                    "建议的门槛是准确率达到 ${percent(QuietRunRules.RECOMMENDED_ACCURACY)}。可以继续静默运行，也可以现在开启通知。"
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            TextButton(
                onClick = { app.settingsRepository.setQuietRun(false) },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) { Text(text = "开启通知") }
        }
    }
}

private fun percent(ratio: Double): String = "${Math.round(ratio * 100)}%"
