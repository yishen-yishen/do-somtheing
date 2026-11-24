package com.example.niyaogansha.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.niyaogansha.data.DurationPresets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DurationPresetSettings(minutes: List<Int>, onSave: suspend (List<Int>) -> Unit) {
    var draft by rememberSaveable { mutableStateOf(minutes.map(Int::toString)) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val parsed = DurationPresets.parseDraft(draft)
    val scope = rememberCoroutineScope()

    Text("全 App 共用，第一项作为新会话初始时长。保留 2～6 项，每项 1～180 分钟；60 分钟显示为 1h。", style = MaterialTheme.typography.bodySmall)
    draft.forEachIndexed { index, value ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = value,
                onValueChange = { text ->
                    draft = draft.toMutableList().also { it[index] = text.take(3) }
                    message = ""
                },
                enabled = !saving,
                modifier = Modifier.weight(1f),
                label = { Text("第 ${index + 1} 项") },
                suffix = { Text("分钟") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = value.toIntOrNull() !in 1..180
            )
            TextButton(
                enabled = !saving && draft.size > DurationPresets.MIN_COUNT,
                onClick = { draft = draft.filterIndexed { i, _ -> i != index }; message = "" }
            ) { Text("删除") }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = !saving && draft.size < DurationPresets.MAX_COUNT, onClick = { draft = draft + ""; message = "" }) { Text("添加一项") }
        TextButton(enabled = !saving, onClick = { draft = DurationPresets.defaults.map(Int::toString); message = "" }) { Text("恢复默认") }
    }
    Button(enabled = !saving && parsed != null, onClick = {
        val selected = parsed ?: return@Button
        saving = true; message = ""; failed = false
        scope.launch {
            try {
                onSave(selected)
                message = "已保存，全 App 已同步"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
                message = "保存失败，请重试；当前修改可能尚未持久保存"
            } finally { saving = false }
        }
    }) { Text(if (saving) "保存中…" else "保存快捷时长") }
    if (message.isNotEmpty()) Text(message, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
}
