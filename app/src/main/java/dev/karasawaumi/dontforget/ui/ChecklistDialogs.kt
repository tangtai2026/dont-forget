package dev.karasawaumi.dontforget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

/**
 * 用键盘输入一段文字的对话框。message 是输入框上面的说明，initial 是打开时已有的文字，光标放在末尾。
 * 内容为空时不能确定。
 */
@Composable
internal fun TextInputDialog(
    title: String,
    message: String?,
    initial: String,
    hint: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column {
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DialogFieldSpacer()
                }
                AppField(value = value, onValueChange = { value = it }, hint = hint)
                if (showError) {
                    Text(
                        text = "内容不能为空",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val text = value.text.trim()
                if (text.isEmpty()) showError = true else onConfirm(text)
            }) { Text(text = "确定") }
        },
        dismissButton = {
            DialogSoftButton(text = "取消", onClick = onDismiss)
        },
    )
}

/** 输入框和上面的说明之间的间距。 */
@Composable
internal fun DialogFieldSpacer() {
    Spacer(modifier = Modifier.height(14.dp))
}

/** 对话框里的次要按钮：浅绿底。 */
@Composable
internal fun DialogSoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.primary,
        ),
        shape = CircleShape,
    ) { Text(text = text) }
}

/** 删除前的确认对话框。确认按钮用陶土色。 */
@Composable
internal fun ConfirmDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmText: String = "确定",
    danger: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (danger) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(text = confirmText) }
        },
        dismissButton = {
            DialogSoftButton(text = "取消", onClick = onDismiss)
        },
    )
}
