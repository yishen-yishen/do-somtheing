package com.example.niyaogansha.system

import android.Manifest
import com.example.niyaogansha.accessibility.LockAccessibilityService
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.niyaogansha.app

class PermissionManager(private val c: Context) {
    val overlay get() = Settings.canDrawOverlays(c)
    // Read the user's choice independently of whether Android has bound the service yet.
    val accessibilityEnabled get() = runCatching {
        val component=ComponentName(c,LockAccessibilityService::class.java)
        Settings.Secure.getString(c.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { ComponentName.unflattenFromString(it)==component } == true
    }.getOrDefault(accessibilityConnected)
    val accessibilityConnected get() = LockAccessibilityService.connected.value
    val notifications get() = (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    fun summary() = "悬浮窗=$overlay 无障碍已启用=$accessibilityEnabled 无障碍已连接=$accessibilityConnected 通知=$notifications"
}
class ScreenStateMonitor(private val c: Context) {
    val unlocked get() = c.getSystemService(PowerManager::class.java).isInteractive && !c.getSystemService(KeyguardManager::class.java).isKeyguardLocked
}
class LockScreenManager(private val c: Context) {
    fun lock(): LockResult {
        val result=if(!PermissionManager(c).accessibilityEnabled)
            LockResult(false,"未启用无障碍锁屏服务，请在设置中开启或手动锁屏")
        else LockAccessibilityService.requestLock()
        c.app.logger.log(if(result.requested) "LOCK_REQUEST" else "LOCK_DENIED","方式=无障碍锁屏；${result.message}")
        return result
    }
}
