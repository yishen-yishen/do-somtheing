package com.mdashen.niyaogansha.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import com.mdashen.niyaogansha.logging.DebugLogger

/** Changes only this app's task cards; it never removes tasks or stops services. */
class RecentTaskVisibility(context:Context,private val log:DebugLogger) {
    private val manager=context.getSystemService(ActivityManager::class.java)
    fun apply(hidden:Boolean) {
        runCatching {
            manager.appTasks.forEach { task ->
                runCatching {
                    val excluded=task.taskInfo.baseIntent.flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS != 0
                    if(excluded!=hidden) {
                        task.setExcludeFromRecents(hidden)
                        log.log("RECENTS_VISIBILITY",if(hidden) "已隐藏本应用多任务卡片" else "已恢复本应用多任务卡片")
                    }
                }.onFailure { log.log("RECENTS_ERROR",it.toString()) }
            }
        }.onFailure { log.log("RECENTS_ERROR",it.toString()) }
    }
}
