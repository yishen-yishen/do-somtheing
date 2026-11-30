package com.mdashen.niyaogansha.service

import android.app.*
import android.content.*
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.mdashen.niyaogansha.R
import com.mdashen.niyaogansha.app
import com.mdashen.niyaogansha.session.SessionState
import com.mdashen.niyaogansha.session.formatTime
import com.mdashen.niyaogansha.system.PermissionManager
import com.mdashen.niyaogansha.ui.MainActivity

class Notifications(private val c: Context) {
    companion object {
        private const val LIVE_COUNTDOWN_ID = 4
        private const val LIVE_CHANNEL = "live_countdown"
        // Public notification extra; the setter itself is not in the API 36 SDK.
        private const val REQUEST_PROMOTION = "android.requestPromotedOngoing"
        private const val PROMOTION_WAIT_MS = 4000L

        fun supportsLiveCountdown(): Boolean =
            Build.VERSION.SDK_INT >= 36 && Build.MANUFACTURER.equals("OPPO", ignoreCase = true)
    }

    private var attemptedDeadline: Long? = null
    private var postedAt: Long? = null
    private var wasPromoted = false
    private var lastCountdownText: String? = null
    private val nm = c.getSystemService(NotificationManager::class.java)
    init {
        nm.createNotificationChannel(NotificationChannel("monitor", "解锁监听状态", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("reminder", "使用时间提醒", NotificationManager.IMPORTANCE_HIGH))
        // A previous process may have stopped before cancelling its countdown.
        if (supportsLiveCountdown()) runCatching { nm.cancel(LIVE_COUNTDOWN_ID) }
    }
    private fun open() = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun ongoing(): Notification = Notification.Builder(c, "monitor").setSmallIcon(R.drawable.ic_app)
        .setContentTitle("你要干啥 · 监听运行中").setContentText("解锁后提醒使用目的；点击进入应用管理会话")
        .setContentIntent(open()).setOngoing(true)
        .addAction(Notification.Action.Builder(null, "停止监听", PendingIntent.getService(c, 1, Intent(c, SessionService::class.java).setAction(SessionService.STOP), PendingIntent.FLAG_IMMUTABLE)).build()).build()
    fun showLiveCountdown(state: SessionState): Boolean {
        if (Build.VERSION.SDK_INT < 36 || !supportsLiveCountdown()) return false
        val now = SystemClock.elapsedRealtime()
        val remaining = state.remaining(now)
        if (remaining == 0L) return false
        return try {
            if (!PermissionManager(c).notifications || !nm.canPostPromotedNotifications()) {
                clearLiveCountdown()
                return false
            }
            if (attemptedDeadline != state.deadline) {
                clearLiveCountdown()
                attemptedDeadline = state.deadline
                nm.createNotificationChannel(NotificationChannel(LIVE_CHANNEL, "实时倒计时", NotificationManager.IMPORTANCE_LOW))
                postLiveCountdown(state.purpose, remaining)
                postedAt = now
            }
            val posted = postedAt ?: return false
            val active = nm.activeNotifications.firstOrNull { it.id == LIVE_COUNTDOWN_ID }
            val promoted = active != null && (active.notification.flags and Notification.FLAG_PROMOTED_ONGOING) != 0
            if (promoted) {
                if (!wasPromoted) c.app.logger.log("LIVE_COUNTDOWN", "系统已提升实时通知")
                wasPromoted = true
                // Update only the active notification, using the existing session tick.
                val text = formatTime(remaining)
                if (text != lastCountdownText) postLiveCountdown(state.purpose, remaining, text)
            } else if (wasPromoted || now - posted >= PROMOTION_WAIT_MS) {
                cancelLiveNotification()
                c.app.logger.log("LIVE_COUNTDOWN", "通知未获提升或已撤下，恢复悬浮窗")
            }
            promoted
        } catch (e: Exception) {
            cancelLiveNotification()
            c.app.logger.log("LIVE_COUNTDOWN_ERROR", e.toString())
            false
        }
    }

    @RequiresApi(36)
    private fun postLiveCountdown(purpose: String, remaining: Long, text: String = formatTime(remaining)) {
        val notification = Notification.Builder(c, LIVE_CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_history)
            .setContentTitle(purpose)
            .setContentText("使用倒计时")
            .setShortCriticalText(text)
            .setContentIntent(open())
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(System.currentTimeMillis() + remaining)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(remaining)
            .addExtras(Bundle().apply { putBoolean(REQUEST_PROMOTION, true) })
            .build()
        nm.notify(LIVE_COUNTDOWN_ID, notification)
        lastCountdownText = text
    }

    fun clearLiveCountdown() {
        cancelLiveNotification()
        attemptedDeadline = null
    }

    private fun cancelLiveNotification() {
        if (postedAt != null) runCatching { nm.cancel(LIVE_COUNTDOWN_ID) }
        postedAt = null
        wasPromoted = false
        lastCountdownText = null
    }

    fun alert(text: String) {
        if (!PermissionManager(c).notifications) { c.app.logger.log("NOTIFICATION_DENIED", text); return }
        try { nm.notify(2, Notification.Builder(c, "reminder").setSmallIcon(R.drawable.ic_app).setContentTitle("你要干啥？")
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open()).setAutoCancel(true).build())
        } catch (e: Exception) { c.app.logger.log("NOTIFICATION_ERROR", e.toString()) }
    }
    fun clearAlert() = nm.cancel(2)
}
