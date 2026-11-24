package com.example.niyaogansha.session

enum class RecordStatus(val title: String) {
    INPUT("等待填写"), RUNNING("使用中"), PAUSED("暂停中"), EXPIRED("已到时，等待处理"), ENDED("已结束")
}
enum class EndReason(val title: String) {
    USER_FINISHED("主动点击结束"), SCREEN_LOCKED("锁屏结束"), TIMEOUT_SCREEN_LOCKED("到时后锁屏结束"),
    REMINDER_DISMISSED("关闭提醒"), AUTO_TIMEOUT("到时自动结束并锁屏"),
    LISTENER_STOPPED("停止监听"), SERVICE_INTERRUPTED("服务中断"),
    APP_CRASH("App 崩溃（系统报告）"), APP_ANR("App 无响应（系统报告）"), SYSTEM_RECLAIMED("系统回收进程"),
    USER_STOPPED("应用被停止（系统报告用户请求）"), APP_INTERRUPTED("App 中断（原因未知）"), DEVICE_REBOOT("设备重启中断"),
    INPUT_SKIPPED("本次不填写/关闭（未开始）"), INPUT_LOCKED("不干啥/锁屏（未开始）"),
    INPUT_INTERRUPTED("填写中断（未开始）"), DISPLAY_FAILED("目的窗口未能显示")
}
data class SessionEvent(val at: Long, val title: String, val detail: String = "")
data class SessionRecord(
    val id: String, val sequence: Long, val source: String, val createdAt: Long,
    val purpose: String? = null, val startedAt: Long? = null, val endedAt: Long? = null,
    val initialMs: Long = 0, val budgetMs: Long = 0, val usedMs: Long = 0, val remainingMs: Long = 0,
    val extensions: Int = 0, val status: RecordStatus = RecordStatus.INPUT,
    val endReason: EndReason? = null, val checkpointAt: Long = createdAt,
    val inputWaitMs: Long = 0, val estimated: Boolean = false, val events: List<SessionEvent> = emptyList()
) {
    fun event(at: Long, title: String, detail: String = "") = copy(events = events + SessionEvent(at, title, detail))
    fun capture(state: SessionState, now: Long, wall: Long): SessionRecord {
        if (status == RecordStatus.ENDED || state.phase == Phase.IDLE) return copy(checkpointAt = wall)
        return copy(usedMs = state.used(now), remainingMs = state.remaining(now), budgetMs = state.totalMs,
            extensions = state.extensions, checkpointAt = wall, status = when(state.phase) {
                Phase.RUNNING -> RecordStatus.RUNNING; Phase.PAUSED -> RecordStatus.PAUSED
                Phase.EXPIRED -> RecordStatus.EXPIRED; Phase.IDLE -> status
            })
    }
    fun finish(reason: EndReason, at: Long?, detectedAt: Long, note: String = "", estimate: Boolean = false): SessionRecord {
        if (status == RecordStatus.ENDED) return this // Never overwrite a primary ending with a later screen broadcast.
        return copy(status = RecordStatus.ENDED, endReason = reason, endedAt = at, estimated = estimated || estimate)
            .event(detectedAt, reason.title, note)
    }
    val overtimeMs: Long get() = (usedMs - budgetMs).coerceAtLeast(0)
}
