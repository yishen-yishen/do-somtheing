package com.example.niyaogansha.service

import android.app.*
import android.content.*
import com.example.niyaogansha.R
import com.example.niyaogansha.app
import com.example.niyaogansha.system.PermissionManager
import com.example.niyaogansha.ui.MainActivity

class Notifications(private val c: Context) {
    private val nm = c.getSystemService(NotificationManager::class.java)
    init {
        nm.createNotificationChannel(NotificationChannel("monitor", "解锁监听状态", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("reminder", "使用时间提醒", NotificationManager.IMPORTANCE_HIGH))
    }
    private fun open() = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun ongoing(): Notification = Notification.Builder(c, "monitor").setSmallIcon(R.drawable.ic_app)
        .setContentTitle("你要干啥 · 监听运行中").setContentText("解锁后提醒使用目的；点击进入应用管理会话")
        .setContentIntent(open()).setOngoing(true)
        .addAction(Notification.Action.Builder(null, "停止监听", PendingIntent.getService(c, 1, Intent(c, SessionService::class.java).setAction(SessionService.STOP), PendingIntent.FLAG_IMMUTABLE)).build()).build()
    fun alert(text: String) {
        if (!PermissionManager(c).notifications) { c.app.logger.log("NOTIFICATION_DENIED", text); return }
        try { nm.notify(2, Notification.Builder(c, "reminder").setSmallIcon(R.drawable.ic_app).setContentTitle("你要干啥？")
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open()).setAutoCancel(true).build())
        } catch (e: Exception) { c.app.logger.log("NOTIFICATION_ERROR", e.toString()) }
    }
    fun clearAlert() = nm.cancel(2)
}
