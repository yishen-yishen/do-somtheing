package com.mdashen.niyaogansha

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.mdashen.niyaogansha.data.AppPreferences
import com.mdashen.niyaogansha.logging.DebugLogger
import com.mdashen.niyaogansha.session.SessionManager
import com.mdashen.niyaogansha.system.RecentTaskVisibility
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class App : Application() {
    lateinit var logger: DebugLogger
    lateinit var manager: SessionManager
    lateinit var recentTaskVisibility: RecentTaskVisibility
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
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
        recentTaskVisibility = RecentTaskVisibility(this,logger)
        scope.launch {
            manager.initialized.await()
            manager.options.map { it.hideFromRecents }.distinctUntilChanged().collect { recentTaskVisibility.apply(it) }
        }
        logger.log("APP", "进程启动")
    }
}
val Context.app: App get() = applicationContext as App
