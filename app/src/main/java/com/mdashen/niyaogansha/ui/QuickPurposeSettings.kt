package com.mdashen.niyaogansha.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mdashen.niyaogansha.data.MAX_QUICK_PURPOSE_LENGTH
import com.mdashen.niyaogansha.data.MAX_QUICK_PURPOSES
import com.mdashen.niyaogansha.data.validQuickPurposes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun QuickPurposeSettings(purposes: List<String>, onSave: suspend (List<String>) -> Unit) {
    var draft by rememberSaveable { mutableStateOf(purposes) }
    var saving by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Text("快捷使用目的", style = MaterialTheme.typography.titleLarge)
    Text("可保留 0～6 项，每项最多 8 个字。", style = MaterialTheme.typography.bodySmall)
    draft.forEachIndexed { index, purpose ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = purpose,
                onValueChange = { value ->
                    val length = value.codePointCount(0, value.length)
                    val end = value.offsetByCodePoints(0, minOf(length, MAX_QUICK_PURPOSE_LENGTH))
                    draft = draft.toMutableList().also { it[index] = value.substring(0, end) }
                    feedback = ""
                },
                modifier = Modifier.weight(1f),
                label = { Text("目的 ${index + 1}") },
                enabled = !saving,
                singleLine = true
            )
            TextButton(enabled = !saving, onClick = {
                draft = draft.filterIndexed { i, _ -> i != index }
                feedback = ""
            }) { Text("删除") }
        }
    }
    OutlinedButton(enabled = !saving && draft.size < MAX_QUICK_PURPOSES, onClick = {
        draft = draft + ""
        feedback = ""
    }) { Text("添加目的") }
    Button(enabled = !saving && validQuickPurposes(draft), onClick = {
        val selected = draft.map(String::trim)
        saving = true
        feedback = ""
        failed = false
        scope.launch {
            try {
                onSave(selected)
                draft = selected
                feedback = "已保存"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
                feedback = "保存失败，请重试"
            } finally {
                saving = false
            }
        }
    }) { Text(if (saving) "保存中…" else "保存快捷目的") }
    if (feedback.isNotEmpty()) {
        Text(feedback, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    }
}
