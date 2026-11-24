package com.mdashen.niyaogansha.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mdashen.niyaogansha.data.DurationPresets
import com.mdashen.niyaogansha.session.*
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
    error: String?, loading: Boolean, onLoadMore: () -> Unit, modifier: Modifier = Modifier
) {
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(22.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item {
            Text("会话日志",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("共 $total 条 · 按发生先后倒序 · 仅保存在本机",style=MaterialTheme.typography.bodySmall)
            Text("未填写目的也会记录；“锁屏结束”不代表事情已完成。调试日志开关不影响此处。",style=MaterialTheme.typography.bodySmall)
        }
        if(error!=null) item { Text(error,color=MaterialTheme.colorScheme.error) }
        if(records.isEmpty()) item { Text("暂无会话记录。开始使用或关闭一次目的输入页后，会在这里显示。") }
        items(records,key={it.id}) { record -> SessionHistoryCard(record,state,now) }
        if(total>records.size) item {
            OutlinedButton(onClick=onLoadMore,enabled=!loading,modifier=Modifier.fillMaxWidth()) { Text(if(loading) "加载中…" else "加载更早记录（已显示 ${records.size}/$total）") }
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
