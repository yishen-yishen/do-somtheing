package com.mdashen.niyaogansha.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.mdashen.niyaogansha.app
import com.mdashen.niyaogansha.system.LockResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Only performs the system lock action. Does not inspect UI or synthesize gestures. */
class LockAccessibilityService : AccessibilityService() {
    companion object {
        private var instance: LockAccessibilityService? = null
        private val connection = MutableStateFlow(false)
        val connected = connection.asStateFlow()
        fun requestLock(): LockResult {
            val service = instance ?: return LockResult(false,"无障碍服务尚未连接，请在设置中启用并等待连接，或手动锁屏")
            return try {
                if(service.systemActions.none { it.id == GLOBAL_ACTION_LOCK_SCREEN })
                    LockResult(false,"系统当前未提供无障碍锁屏动作，请手动锁屏")
                else if(service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN))
                    LockResult(true,"无障碍系统锁屏动作已接受，尚待系统锁定确认")
                else LockResult(false,"系统未接受无障碍锁屏请求，请手动锁屏")
            } catch(e:Exception) {
                service.app.logger.log("ACCESSIBILITY_LOCK_ERROR",e.toString())
                LockResult(false,"无障碍锁屏调用失败，请手动锁屏，并查看调试日志")
            }
        }
    }
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance=this; connection.value=true
        app.logger.log("ACCESSIBILITY_CONNECTED","仅启用系统锁屏动作，无页面读取和手势能力")
        app.manager.noteEvent("无障碍锁屏服务已连接")
    }
    private fun disconnected() {
        if(instance!==this) return
        instance=null; connection.value=false
        app.logger.log("ACCESSIBILITY_DISCONNECTED","无障碍锁屏不可用，请手动锁屏")
        app.manager.noteEvent("无障碍锁屏服务已断开")
    }
    override fun onUnbind(intent:Intent?):Boolean { disconnected(); return super.onUnbind(intent) }
    override fun onDestroy() { disconnected(); super.onDestroy() }
    override fun onAccessibilityEvent(event:AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
