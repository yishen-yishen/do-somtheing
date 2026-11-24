package com.mdashen.niyaogansha.session

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context

internal data class RecoveryCause(val reason: EndReason, val endedAt: Long?, val note: String)
internal fun recoveryCause(context: Context, saved: SessionRepository.Runtime, boot: Int): RecoveryCause {
    if (boot >= 0 && saved.boot >= 0 && boot != saved.boot) return RecoveryCause(EndReason.DEVICE_REBOOT, null,
        "开机计数变化；实际结束时刻未知，时长和剩余时间采用末次持久化快照")
    val exit = runCatching { context.getSystemService(ActivityManager::class.java)
        .getHistoricalProcessExitReasons(context.packageName, saved.pid, 8).firstOrNull { it.pid == saved.pid && it.timestamp >= saved.checkpointAt - 1_000 } }.getOrNull()
    if (exit == null) return RecoveryCause(EndReason.APP_INTERRUPTED, null,
        "重建时发现未结束记录；无法确认退出原因或实际结束时刻；采用末次持久化快照")
    val reason = when(exit.reason) {
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> EndReason.APP_CRASH
        ApplicationExitInfo.REASON_ANR -> EndReason.APP_ANR
        ApplicationExitInfo.REASON_LOW_MEMORY -> EndReason.SYSTEM_RECLAIMED
        ApplicationExitInfo.REASON_USER_REQUESTED -> EndReason.USER_STOPPED
        else -> EndReason.APP_INTERRUPTED
    }
    return RecoveryCause(reason, exit.timestamp,
        "系统退出报告 reason=${exit.reason}，${exit.description.orEmpty()}；使用/剩余时长是末次快照，进程中断期间不可精确追溯。${if(reason==EndReason.USER_STOPPED) "用户请求不能细分为强行停止或移除最近任务。" else ""}")
}
