package com.mdashen.niyaogansha.session

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import com.mdashen.niyaogansha.data.*
import com.mdashen.niyaogansha.logging.DebugLogger
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID
import java.time.ZoneId

/** All mutations are on Main; a single writer atomically commits runtime and history. */
class SessionManager(context: Context, private val prefs: AppPreferences, private val log: DebugLogger) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = SessionRepository(context)
    private val boot = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1)
    private data class Save(val runtime: SessionRepository.Runtime, val record: SessionRecord?, val ack: CompletableDeferred<Unit>?)
    private val saves = Channel<Save>(Channel.UNLIMITED)
    private val optionSaves = Channel<Pair<Options, CompletableDeferred<Unit>?>>(Channel.UNLIMITED)
    private var sequence = 0L
    private var loadedLimit = 50
    private var promptAnchor = -1L
    val state = MutableStateFlow(SessionState())
    val currentRecord = MutableStateFlow<SessionRecord?>(null)
    val records = MutableStateFlow<List<SessionRecord>>(emptyList())
    val recordCount = MutableStateFlow(0)
    val summaryRevision = MutableStateFlow(0L)
    val historyError = MutableStateFlow<String?>(null)
    val loadingHistory = MutableStateFlow(false)
    val options = MutableStateFlow(Options())
    val running = MutableStateFlow(false)
    val ready = MutableStateFlow(false)
    val initialized = scope.async {
        try {
            options.value = prefs.loadOptions(); log.enabled = options.value.debug
            withContext(Dispatchers.IO) {
                sequence = repository.maxSequence()
                val saved = repository.loadRuntime()
                if (saved != null) {
                    val open = saved.activeId?.let(repository::read)
                    if (open != null && open.status != RecordStatus.ENDED) {
                        val cause = recoveryCause(context, saved, boot)
                        val recovered = open.capture(saved.state.recovered(),0,saved.checkpointAt)
                        val ended = recovered.finish(cause.reason, cause.endedAt, System.currentTimeMillis(), cause.note, estimate = true)
                        repository.save(runtime(SessionState(), null), ended)
                        log.log("RECOVERY_END", cause.note)
                    } else repository.save(runtime(SessionState(), null), null)
                } else {
                    val legacy = prefs.loadSession()
                    val imported = if (legacy.phase != Phase.IDLE) {
                        val wall = System.currentTimeMillis()
                        SessionRecord(UUID.randomUUID().toString(), ++sequence, "旧版会话迁移", wall,
                            purpose=legacy.purpose, initialMs=(legacy.totalMs-legacy.extensions*SessionState.EXTENSION_MS).coerceAtLeast(0),
                            budgetMs=legacy.totalMs, usedMs=(legacy.totalMs-legacy.remainingMs).coerceAtLeast(0), remainingMs=legacy.remainingMs,
                            extensions=legacy.extensions, status=RecordStatus.PAUSED, estimated=true)
                            .finish(EndReason.APP_INTERRUPTED,null,wall,"旧版没有结构化日志；原始开始/结束时刻未知，使用时长由旧预算差值估算",true)
                    } else null
                    repository.save(runtime(SessionState(),null),imported)
                    prefs.saveSession(SessionState()) // one-time migration; new snapshots live in SQLite.
                }
                records.value = repository.recent(loadedLimit)
                recordCount.value = repository.count()
            }
        } catch (e: Exception) { historyError.value = "会话存储读取失败：${e.message}"; log.log("STORAGE_ERROR",e.toString()) }
        ready.value = true
    }
    init {
        scope.launch {
            initialized.await()
            for (save in saves) try {
                withContext(Dispatchers.IO) { repository.save(save.runtime,save.record) }
                if (save.record?.status == RecordStatus.ENDED) summaryRevision.value++
                historyError.value = null; save.ack?.complete(Unit)
            } catch (e: Exception) {
                historyError.value = "会话记录尚未保存：${e.message}"
                log.log("SAVE_ERROR",e.toString()); save.ack?.completeExceptionally(e)
            }
        }
        scope.launch {
            initialized.await()
            for ((o, ack) in optionSaves) runCatching { prefs.saveOptions(o) }
                .onSuccess { ack?.complete(Unit) }
                .onFailure { log.log("SAVE_ERROR",it.toString()); ack?.completeExceptionally(it) }
        }
    }
    private fun runtime(s: SessionState, active: String?) = SessionRepository.Runtime(s,active,System.currentTimeMillis(),Process.myPid(),boot)
    private fun publish(record: SessionRecord) {
        val exists = records.value.any { it.id == record.id }
        records.value = (records.value.filterNot { it.id == record.id } + record).sortedByDescending { it.sequence }.take(loadedLimit)
        if (!exists && record.sequence == sequence && recordCount.value < sequence) recordCount.value++
    }
    private fun captured(): SessionRecord? {
        val now = SystemClock.elapsedRealtime(); val wall = System.currentTimeMillis()
        return currentRecord.value?.capture(state.value,now,wall)?.let {
            if (it.status == RecordStatus.INPUT && promptAnchor >= 0) it.copy(inputWaitMs=(now-promptAnchor).coerceAtLeast(0)) else it
        }
    }
    private fun enqueue(record: SessionRecord? = captured(), ack: CompletableDeferred<Unit>? = null, active: String? = currentRecord.value?.id) {
        if (record != null) {
            if (record.id == currentRecord.value?.id) currentRecord.value = record
            publish(record)
        }
        saves.trySend(Save(runtime(state.value.snapshot(SystemClock.elapsedRealtime()),active),record,ack))
    }
    fun checkpoint() { if (ready.value) enqueue() }
    private fun change(s: SessionState, title: String, note: String = "") {
        state.value = s
        currentRecord.value = captured()?.event(System.currentTimeMillis(),title,note)
        enqueue()
    }
    fun openPrompt(source: String, selectedMinutes: Int = DurationPresets.initialMinutes(options.value.quickMinutes)) {
        if (!ready.value || state.value.phase != Phase.IDLE) return
        if (currentRecord.value?.status == RecordStatus.INPUT && currentRecord.value?.source == source) return
        if (currentRecord.value != null) endInBackground(EndReason.INPUT_INTERRUPTED,"切换目的输入入口")
        val wall = System.currentTimeMillis()
        promptAnchor = SystemClock.elapsedRealtime()
        currentRecord.value = SessionRecord(UUID.randomUUID().toString(),++sequence,source,wall,
            initialMs=selectedMinutes*60_000L,budgetMs=selectedMinutes*60_000L,remainingMs=selectedMinutes*60_000L)
            .event(wall,"目的输入已显示")
        enqueue()
    }
    fun failedPrompt(source: String, note: String) {
        if (!ready.value || state.value.phase != Phase.IDLE || currentRecord.value != null) return
        val wall=System.currentTimeMillis()
        currentRecord.value=SessionRecord(UUID.randomUUID().toString(),++sequence,source,wall)
            .event(wall,"目的输入请求未能显示",note)
        endInBackground(EndReason.DISPLAY_FAILED,note)
    }
    private fun begin(purpose: String, minutes: Int, source: String) {
        check(state.value.phase == Phase.IDLE)
        val now=SystemClock.elapsedRealtime(); val wall=System.currentTimeMillis()
        val record = captured() ?: SessionRecord(UUID.randomUUID().toString(),++sequence,source,wall)
        state.value = state.value.start(purpose,minutes,now).copy(id=record.id)
        currentRecord.value = record.copy(purpose=purpose.trim(),startedAt=wall,initialMs=minutes*60_000L,
            budgetMs=minutes*60_000L,remainingMs=minutes*60_000L,status=RecordStatus.RUNNING)
            .event(wall,"开始使用","预计 ${minutes} 分钟")
        promptAnchor=-1
    }
    fun start(purpose: String, minutes: Int, source: String = "首页") {
        begin(purpose,minutes,source); enqueue(); log.log("START","目的：$purpose；预计时长：${minutes}分钟")
    }
    fun tick() {
        val next=state.value.tick(SystemClock.elapsedRealtime())
        if(next!=state.value) { change(next,"倒计时到时","提醒待处理；实际亮屏使用时间仍记录"); log.log("TIMEOUT","会话时间到") }
    }
    fun pause(note: String = "熄屏暂停，尚未确认锁定") {
        if (state.value.usageAnchor < 0 && state.value.phase != Phase.RUNNING) return
        change(state.value.pause(SystemClock.elapsedRealtime()),"暂停计时",note)
    }
    fun resume() {
        val next=state.value.resume(SystemClock.elapsedRealtime())
        if(next!=state.value) { change(next,"恢复计时"); log.log("RESUME","恢复剩余计时") }
    }
    fun extend() {
        if(state.value.phase==Phase.EXPIRED && state.value.extensions<SessionState.MAX_EXTENSIONS) {
            change(state.value.extend(SystemClock.elapsedRealtime()),"延期","增加5分钟；本会话仅允许1次")
            log.log("EXTEND","延期次数 ${state.value.extensions}/1")
        }
    }
    suspend fun end(reason: EndReason = EndReason.USER_FINISHED, note: String = "", selectedMinutes: Int? = null): String? {
        initialized.await()
        var record=captured() ?: return null
        if(record.status==RecordStatus.INPUT && (reason==EndReason.INPUT_SKIPPED || reason==EndReason.INPUT_LOCKED)) {
            val selected=selectedMinutes?.takeIf { it in 1..180 }?.times(60_000L) ?: 0L
            record=record.copy(initialMs=selected,budgetMs=selected,remainingMs=selected)
        }
        val wall=System.currentTimeMillis(); val ended=record.finish(reason,wall,wall,note)
        state.value=SessionState(); currentRecord.value=null; promptAnchor=-1
        val ack=CompletableDeferred<Unit>(); enqueue(ended,ack,null); ack.await()
        log.log("END","${reason.title}；已使用=${ended.usedMs}ms；剩余=${ended.remainingMs}ms；延期=${ended.extensions}；状态已持久化")
        return ended.id
    }
    fun endInBackground(reason: EndReason, note: String = "", selectedMinutes: Int? = null) {
        scope.launch { runCatching { end(reason,note,selectedMinutes) }.onFailure { log.log("END_ERROR",it.toString()) } }
    }
    fun interruptPrompt(note: String) {
        if(currentRecord.value?.status==RecordStatus.INPUT)
            endInBackground(EndReason.INPUT_INTERRUPTED,note)
    }
    fun noteEvent(title: String, note: String = "") {
        currentRecord.value=captured()?.event(System.currentTimeMillis(),title,note)
        if(currentRecord.value!=null) enqueue()
    }
    fun noteEventFor(id: String, title: String, note: String = "") {
        scope.launch {
            val record=records.value.firstOrNull { it.id==id } ?: withContext(Dispatchers.IO) { repository.read(id) } ?: return@launch
            enqueue(record.event(System.currentTimeMillis(),title,note))
        }
    }
    internal suspend fun loadSummary(period: HistoryPeriod, excludeBlank: Boolean): List<HistoryBucket> {
        initialized.await()
        return withContext(Dispatchers.IO) { repository.summarize(period, excludeBlank, ZoneId.systemDefault()) }
    }

    fun loadMoreHistory() {
        if(loadingHistory.value) return
        loadingHistory.value=true; loadedLimit+=50
        scope.launch {
            try {
                val page=withContext(Dispatchers.IO) { repository.recent(loadedLimit) }
                records.value=(page.associateBy { it.id }+records.value.associateBy { it.id }).values.sortedByDescending { it.sequence }.take(loadedLimit)
            } catch(e:Exception) { historyError.value="历史加载失败：${e.message}" }
            finally { loadingHistory.value=false }
        }
    }
    fun update(transform: (Options) -> Options) {
        val next = transform(options.value)
        options.value = next
        log.enabled = next.debug
        optionSaves.trySend(next to null)
    }

    suspend fun updateQuickMinutes(minutes: List<Int>) {
        require(DurationPresets.isValid(minutes))
        savePresetOptions(options.value.copy(quickMinutes = minutes.toList()))
    }

    suspend fun updateQuickPurposes(purposes: List<String>) {
        require(validQuickPurposes(purposes))
        val current = options.value
        val order = if (current.quickPurposes == purposes) current.recentPurposeIndices else emptyList()
        savePresetOptions(current.copy(quickPurposes = purposes.toList(), recentPurposeIndices = order))
    }

    fun selectQuickPurpose(index: Int, purpose: String) {
        val current = options.value
        if (current.quickPurposes.getOrNull(index) != purpose) return
        val order = listOf(index) + current.recentPurposeIndices.filter { it != index }
        if (order != current.recentPurposeIndices) update { it.copy(recentPurposeIndices = order) }
    }

    private suspend fun savePresetOptions(next: Options) {
        options.value = next
        val ack = CompletableDeferred<Unit>()
        optionSaves.send(next to ack)
        ack.await()
    }
}
