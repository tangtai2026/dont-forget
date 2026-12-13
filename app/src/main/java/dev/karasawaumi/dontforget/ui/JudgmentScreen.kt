package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.karasawaumi.dontforget.DontForgetApp
import dev.karasawaumi.dontforget.data.EventRecordEntity
import dev.karasawaumi.dontforget.data.Handling
import dev.karasawaumi.dontforget.data.Mark
import dev.karasawaumi.dontforget.logic.QuietRunRules
import dev.karasawaumi.dontforget.logic.ReminderStats
import dev.karasawaumi.dontforget.logic.dayStart
import kotlinx.coroutines.launch

/** 判断记录页：按日期列出每一次“认为情境发生并已提醒”的判断，可以标记为对或不对。 */
@Composable
fun JudgmentScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as DontForgetApp
    val records by app.database.eventRecordDao().observeJudgments()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val reminders by app.database.reminderRecordDao().observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val coroutineScope = rememberCoroutineScope()
    val onMark: (EventRecordEntity, Mark) -> Unit = { record, mark ->
        coroutineScope.launch { app.database.eventRecordDao().mark(record.id, mark) }
    }
    val now = System.currentTimeMillis()
    // 记录按时间从新到旧，按天分组后每天一张卡片。
    val groups = records.groupBy { dayStart(it.at) }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(title = "判断记录", onBack = onBack)
        if (records.isEmpty()) {
            AccuracyCard(
                marks = emptyList(),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
            )
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = "还没有判断记录", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "应用认为某个情境发生并提醒时，会在这里记下一条，方便你核对判断得对不对。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                item(key = "accuracy") { AccuracyCard(marks = records.map { it.mark }) }
                // 有提醒记录或已标记的判断之后，显示规格文档第 2 节的三个比例。
                if (reminders.isNotEmpty() || records.any { it.mark != null }) {
                    item(key = "stats") { ReminderStatsCard(handlings = reminders.map { it.handling }, marks = records.map { it.mark }) }
                }
                groups.forEach { (day, dayRecords) ->
                    item(key = "day_$day") { DayHead(text = dayLabel(day, now)) }
                    item(key = "card_$day") {
                        AppCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                            dayRecords.forEach { record ->
                                JudgmentRow(record = record, onMark = { onMark(record, it) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一天的小标题，例如“今天”。 */
@Composable
private fun DayHead(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
    )
}

/** 准确率卡片：大字是准确率，旁边写明已标记的条数。 */
@Composable
internal fun AccuracyCard(marks: List<Mark?>, modifier: Modifier = Modifier) {
    val accuracy = QuietRunRules.accuracy(marks)
    val marked = marks.count { it != null }
    val correct = marks.count { it == Mark.CORRECT }
    AppCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (accuracy == null) "—" else percent(accuracy),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = if (accuracy == null) {
                    "判断准确率\n标记判断记录后显示"
                } else {
                    "判断准确率\n已标记 $marked 条，其中 $correct 条是对的"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 提醒统计卡片（规格文档第 2 节）：处理率、跳过率和误报率。漏报没有留下记录，无法统计。 */
@Composable
private fun ReminderStatsCard(handlings: List<Handling?>, marks: List<Mark?>) {
    val text2 = MaterialTheme.colorScheme.onSurfaceVariant
    AppCard(modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Stat(value = ReminderStats.handledRatio(handlings), label = "处理率")
            Stat(value = ReminderStats.skippedRatio(handlings), label = "跳过率")
            Stat(value = ReminderStats.falseAlarmRatio(marks), label = "误报率")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "共提醒 ${handlings.size} 次。误报率按已标记的判断计算。",
            style = MaterialTheme.typography.bodySmall,
            color = text2,
        )
    }
}

/** 统计卡片里的一项：大字是比例，下面是名称。还没有数据时显示“—”。 */
@Composable
private fun RowScope.Stat(value: Double?, label: String) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = if (value == null) "—" else percent(value),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 一条判断记录：时间、情境标签、原因，以及“对”“不对”两个按钮。标记之后显示结果，点结果可以改成另一种。 */
@Composable
internal fun JudgmentRow(record: EventRecordEntity, onMark: (Mark) -> Unit) {
    val text2 = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = timeText(record.at), style = MaterialTheme.typography.bodySmall, color = text2, modifier = Modifier.width(40.dp))
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
            Text(
                text = record.contextTitle,
                style = MaterialTheme.typography.labelSmall,
                color = primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = record.reason,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp, lineHeight = 19.sp),
            modifier = Modifier.weight(1f),
            maxLines = 2,
        )
        Spacer(modifier = Modifier.width(10.dp))
        when (record.mark) {
            null -> MarkButtons(onMark = onMark)
            Mark.CORRECT -> MarkedText(correct = true, onClick = { onMark(Mark.WRONG) })
            Mark.WRONG -> MarkedText(correct = false, onClick = { onMark(Mark.CORRECT) })
        }
    }
}

/** 还没有标记时的两个选项：“对”“不对”。 */
@Composable
private fun MarkButtons(onMark: (Mark) -> Unit) {
    val text2 = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.background(MaterialTheme.colorScheme.background, CircleShape)) {
        Row(Modifier.padding(3.dp)) {
            listOf(Mark.CORRECT to "对", Mark.WRONG to "不对").forEach { (mark, label) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = text2,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onMark(mark) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** 标记后的结果。点一下改成另一种标记。 */
@Composable
private fun MarkedText(correct: Boolean, onClick: () -> Unit) {
    val text2 = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val mark = if (correct) "判断对了" else "判断不对"
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (correct) "已标记对，点击改为不对" else "已标记不对，点击改为对" }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = if (correct) IconCheck else IconClose,
            contentDescription = null,
            tint = if (correct) primary else text2,
            modifier = Modifier.size(14.dp),
        )
        Text(text = mark, style = MaterialTheme.typography.bodySmall, color = text2)
    }
}

internal fun percent(ratio: Double): String = "${Math.round(ratio * 100)}%"
