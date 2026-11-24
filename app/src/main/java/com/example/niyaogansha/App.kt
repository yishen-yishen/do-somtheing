package com.example.niyaogansha

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.example.niyaogansha.data.AppPreferences
import com.example.niyaogansha.logging.DebugLogger
import com.example.niyaogansha.session.SessionManager

class App : Application() {
    lateinit var logger: DebugLogger
    lateinit var manager: SessionManager
    override fun onCreate() {
        super.onCreate()
        // Upgrade cleanup only: discard settings and notification channel of the removed feature.
        deleteSharedPreferences("lockscreen_experiment")
        getSystemService(NotificationManager::class.java).apply {
            cancel(3)
            deleteNotificationChannel("lock_experiment")
        }
        logger = DebugLogger(this)
        manager = SessionManager(this, AppPreferences(this), logger)
        logger.log("APP", "进程启动")
    }
}
val Context.app: App get() = applicationContext as App
