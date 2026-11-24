package com.mdashen.niyaogansha.logging

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class DebugLogger(context: Context) {
    private val file = File(context.filesDir, "events.txt")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    val lines = MutableStateFlow("")
    @Volatile var enabled = false
    init { scope.launch { lines.value = runCatching { file.readText() }.getOrDefault("") } }
    fun log(type: String, detail: String = "") {
        if (!enabled) return
        val text = "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.CHINA).format(Date())} [$type] $detail\n"
        scope.launch {
            val next = (lines.value + text).takeLast(160_000).let { if (it.length == 160_000) it.substringAfter('\n') else it }
            lines.value = next
            runCatching { file.writeText(next) }
            android.util.Log.i("Niyaogansha", "$type $detail")
        }
    }
    fun clear() { scope.launch { lines.value = ""; runCatching { file.writeText("") } } }
}
