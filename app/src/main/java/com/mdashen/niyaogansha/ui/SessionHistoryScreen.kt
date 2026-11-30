package com.mdashen.niyaogansha.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mdashen.niyaogansha.data.DurationPresets
import com.mdashen.niyaogansha.session.*
import kotlinx.coroutines.CancellationException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun stamp(ms: Long?): String = ms?.let { SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(Date(it)) } ?: "未知"
private fun duration(ms: Long): String {
    val s=ms.coerceAtLeast(0)/1000
    return if(s>=3600) "%d小时%02d分%02d秒".format(s/3600,(s/60)%60,s%60) else "%d分%02d秒".format(s/60,s%60)
}

@Composable
internal fun SessionHistoryScreen(
    records: List<SessionRecord>, total: Int, state: SessionState, now: Long,
    error: String?, loading: Boolean, onLoadMore: () -> Unit,
    summaryRevision: Long, loadSummary: suspend (HistoryPeriod, Boolean) -> List<HistoryBucket>,
    modifier: Modifier = Modifier
) {
    var period by rememberSaveable { mutableStateOf<HistoryPeriod?>(null) }
    var excludeBlank by rememberSaveable { mutableStateOf(false) }
    val selected = period
    var summary by remember(selected, excludeBlank) { mutableStateOf<List<HistoryBucket>?>(null) }
    var summaryError by remember(selected, excludeBlank) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(selected, excludeBlank, summaryRevision, retry) {
        if (selected != null) {
            summaryError = false
            try {
                summary = loadSummary(selected, excludeBlank)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                summaryError = true
            }
        }
    }

    val visibleRecords = if (excludeBlank) records.filter { !it.purpose.isNullOrBlank() } else records
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("会话日志", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected == null, onClick = { period = null }, label = { Text("明细") })
                HistoryPeriod.entries.forEach { option ->
                    FilterChip(selected == option, onClick = { period = option }, label = { Text(option.label) })
                }
            }
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("排除未填写目的", Modifier.weight(1f))
                Switch(excludeBlank, onCheckedChange = { excludeBlank = it })
            }
            Text(
                if (selected == null) "共 $total 条记录 · 按发生先后倒序"
                else "按会话开始日归类，只汇总已结束会话。",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (error != null) item { Text(error, color = MaterialTheme.colorScheme.error) }
        if (selected == null) {
            if (visibleRecords.isEmpty()) item {
                Text(if (excludeBlank) "当前没有符合条件的记录。" else "暂无会话记录。")
            }
            items(visibleRecords, key = { it.id }) { record -> SessionHistoryCard(record, state, now) }
            if (total > records.size) item {
                OutlinedButton(onClick = onLoadMore, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                    Text(if (loading) "加载中…" else "加载更早记录（已加载 ${records.size}/$total）")
                }
            }
        } else {
            val buckets = summary
            when {
                summaryError -> item {
                    Text("暂时无法加载汇总。", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { retry++ }) { Text("重试") }
                }
                buckets == null -> item { CircularProgressIndicator() }
                buckets.isEmpty() -> item { Text("没有符合条件的已结束会话。") }
                else -> buckets.forEach { bucket ->
                    item(key = "period-${bucket.start}") {
                        Text(selected.title(bucket.start), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    items(bucket.purposes) { total ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(total.purpose ?: "未填写目的", style = MaterialTheme.typography.titleMedium)
                                Text("共 ${total.count} 次 · 总计 ${duration(total.usedMs)}${if (total.estimated) "（含估算）" else ""}",
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(r: SessionRecord, state: SessionState, now: Long) {
    var expanded by rememberSaveable(r.id) { mutableStateOf(false) }
    val live = r.id==state.id && state.phase!=Phase.IDLE && r.status!=RecordStatus.ENDED
    val used = if(live) state.used(now) else r.usedMs
    val remaining = if(live) state.remaining(now) else r.remainingMs
    val started = !r.purpose.isNullOrBlank()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Text(r.purpose?.takeIf { it.isNotBlank() } ?: "未填写目的",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            Text("${stamp(r.createdAt)} · ${r.endReason?.title ?: r.status.title}",color=MaterialTheme.colorScheme.primary)
            Text("来源：${r.source}",style=MaterialTheme.typography.bodySmall)
            if(started) {
                Text("使用时长：${duration(used)}${if(r.estimated) "（末次快照估算）" else ""}",fontWeight=FontWeight.Medium)
                Text("${if(r.status==RecordStatus.ENDED) "结束时剩余" else "剩余时间"}：${duration(remaining)}${if(r.estimated) "（估算）" else ""}")
                Text("原定 ${duration(r.initialMs)} · 含延期预算 ${duration(r.budgetMs)}",style=MaterialTheme.typography.bodySmall)
                if(used>r.budgetMs) Text("其中超预算使用：${duration(used-r.budgetMs)}",style=MaterialTheme.typography.bodySmall)
            } else {
                Text("未开始计时 · 使用时长 0分00秒")
                if(r.initialMs>0) Text("选择时长：${DurationPresets.label((r.initialMs/60_000).toInt())}（未启动倒计时）")
            }
            Text(if(r.extensions==0) "未延期" else "已延期 ${r.extensions} 次 · 共增加 ${duration(r.extensions*SessionState.EXTENSION_MS)}")
            if(r.status==RecordStatus.ENDED) Text("结束方式：${r.endReason?.title ?: "未知"}")
            TextButton(onClick={expanded=!expanded}) { Text(if(expanded) "收起详情" else "全部会话信息与事件（${r.events.size}）") }
            if(expanded) {
                HorizontalDivider()
                Text("记录创建：${stamp(r.createdAt)}",style=MaterialTheme.typography.bodySmall)
                Text("目的提交：${stamp(r.startedAt)}",style=MaterialTheme.typography.bodySmall)
                Text("结束时间：${stamp(r.endedAt)}",style=MaterialTheme.typography.bodySmall)
                Text("最后快照：${stamp(r.checkpointAt)}",style=MaterialTheme.typography.bodySmall)
                Text("填写等待：${duration(r.inputWaitMs)}${if(r.estimated) "（可能不完整）" else ""}",style=MaterialTheme.typography.bodySmall)
                if(r.estimated) Text("中断期间不可精确追溯；使用/剩余时长来自最后持久化快照，不代表实际退出瞬间。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
                r.events.forEach { event ->
                    Text("${stamp(event.at)}  ${event.title}",style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.Medium)
                    if(event.detail.isNotBlank()) Text(event.detail,style=MaterialTheme.typography.bodySmall)
                }
                Text("记录 ID：${r.id}",style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}
