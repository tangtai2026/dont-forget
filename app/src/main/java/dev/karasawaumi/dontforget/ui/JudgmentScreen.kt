package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.data.Mark
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val recordTime = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

/** 判断记录页：列出每一次“认为情境发生并已提醒”的判断，可以标记为对或不对。 */
@Composable
fun JudgmentScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as DontForgetApp
    val records by app.database.eventRecordDao().observeJudgments()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(text = "返回") }
            Text(
                text = "判断记录",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (records.isEmpty()) {
            Text(
                text = "还没有判断记录",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp),
            )
        }
        LazyColumn {
            items(records, key = { it.id }) { record ->
                JudgmentRow(
                    record = record,
                    onMark = { mark ->
                        coroutineScope.launch { app.database.eventRecordDao().mark(record.id, mark) }
                    },
                )
            }
        }
    }
}

/** 一条判断记录：时间、情境、原因、用户的标记，以及“对”“不对”两个按钮。 */
@Composable
internal fun JudgmentRow(record: EventRecordEntity, onMark: (Mark) -> Unit) {
    val markText = when (record.mark) {
        Mark.CORRECT -> "已标记对"
        Mark.WRONG -> "已标记不对"
        null -> "未标记"
    }
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = "${recordTime.format(Date(record.at))} ${record.contextTitle} ${record.reason} $markText",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
        )
        TextButton(onClick = { onMark(Mark.CORRECT) }) { Text(text = "对") }
        TextButton(onClick = { onMark(Mark.WRONG) }) { Text(text = "不对") }
    }
}
