package com.mdashen.niyaogansha.service

import android.app.KeyguardManager
import android.app.Service
import android.content.*
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.*
import com.mdashen.niyaogansha.app
import com.mdashen.niyaogansha.overlay.OverlayManager
import com.mdashen.niyaogansha.receiver.UnlockReceiver
import com.mdashen.niyaogansha.session.*
import com.mdashen.niyaogansha.system.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

class SessionService : Service() {
    companion object {
        const val START="monitor.start"; const val STOP="monitor.stop"; const val TEST="monitor.test"
        const val HIDE="overlay.hide"; const val RETURN="overlay.return"; const val END="session.end"; const val LOCK="session.lock"; const val EXTEND="session.extend"; const val BEGIN="session.begin"
        var alive=false; private set
    }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val m get()=app.manager
    private val log get()=app.logger
    private val keyguard get()=getSystemService(KeyguardManager::class.java)
    private lateinit var overlay: OverlayManager
    private lateinit var notifications: Notifications
    private lateinit var receiver: UnlockReceiver
    private var registered=false
    private var suppressed=false
    private var lastPresent=-10_000L
    private var lastPermissions=""
    private var lastCheckpoint=0L
    private var lastFallback=""
    private var handledExpiry=false
    private var foregroundOk=false
    private var finishing=false
    private var pendingUnlock=false
    private var lockCheck: Job?=null
    private var ownLockRecord: String?=null
    private val appOpsWatcher=android.app.AppOpsManager.OnOpChangedListener { op,pkg ->
        if(op==android.app.AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW && pkg==packageName) scope.launch {
            checkPermissions()
            if(!PermissionManager(this@SessionService).overlay) {
                m.noteEvent("悬浮窗权限撤销")
                m.interruptPrompt("悬浮窗权限撤销")
                overlay.hide(); fallback("悬浮窗权限已撤销，请在首页操作")
            }
        }
    }
    override fun onBind(intent: Intent?)=null
    override fun onCreate() {
        super.onCreate(); alive=true; notifications=Notifications(this)
        overlay=OverlayManager(this,
            { p,n -> if(!finishing && m.state.value.phase==Phase.IDLE) { m.start(p,n,"解锁后悬浮窗"); handledExpiry=false; render() } },
            { lock -> finish(lock) },
            { extend() },
            { fallback(it) },
            { minutes -> finish(false,EndReason.INPUT_SKIPPED,selectedMinutes=minutes) },
            { minutes -> finish(true,EndReason.INPUT_LOCKED,"用户选择不干啥，未开始计时",selectedMinutes=minutes) },
            { finish(false,EndReason.REMINDER_DISMISSED) }
        )
        try {
            if(Build.VERSION.SDK_INT>=34) startForeground(1,notifications.ongoing(),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(1,notifications.ongoing())
            foregroundOk=true
        } catch(e:Exception) { log.log("FGS_ERROR",e.toString()); stopSelf(); return }
        log.log("SERVICE_CREATE","前台服务已启动（specialUse）")
        scope.launch {
            m.initialized.await()
            receiver=UnlockReceiver(::screenEvent)
            val filter=IntentFilter().apply { addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) }
            try {
                if(Build.VERSION.SDK_INT>=33) registerReceiver(receiver,filter,Context.RECEIVER_EXPORTED) else registerReceiver(receiver,filter)
            } catch(e:Exception) { log.log("RECEIVER_ERROR",e.toString()); stopSelf(); return@launch }
            registered=true; m.running.value=true
            runCatching { getSystemService(android.app.AppOpsManager::class.java).startWatchingMode(android.app.AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,packageName,appOpsWatcher) }
                .onFailure { log.log("APP_OPS_ERROR",it.toString()) }
            log.log("RECEIVER","解锁监听已注册")
            launch { m.options.collectLatest { checkPermissions(); render() } }
            m.state.collectLatest { state ->
                if(state.phase!=Phase.RUNNING) { render(); return@collectLatest }
                while(isActive) {
                    val now=SystemClock.elapsedRealtime(); checkPermissions()
                    if(!ScreenStateMonitor(this@SessionService).unlocked) {
                        notifications.clearLiveCountdown()
                        m.pause(); overlay.hide()
                        if(keyguard.isKeyguardLocked) confirmedLock(state.id)
                    } else { m.tick(); render() }
                    if(now-lastCheckpoint>=10_000 && m.state.value.phase==Phase.RUNNING) { m.checkpoint(); lastCheckpoint=now }
                    delay(1000)
                }
            }
        }
    }
    override fun onStartCommand(intent: Intent?,flags:Int,startId:Int):Int {
        if(!foregroundOk) return START_NOT_STICKY
        scope.launch {
            m.initialized.await()
            when(intent?.action) {
                STOP -> finish(false,EndReason.LISTENER_STOPPED,stopAfter=true)
                TEST -> if(!finishing) {
                    overlay.resetDismissed(); suppressed=false; lastFallback=""
                    if(m.state.value.phase==Phase.IDLE) overlay.input() else { m.resume(); render() }
                }
                HIDE -> { notifications.clearLiveCountdown(); suppressed=true; m.interruptPrompt("进入系统权限/文件选择页面"); overlay.hide(); log.log("OVERLAY_HIDE","系统设置引导") }
                RETURN -> { suppressed=false; lastFallback=""; checkPermissions(); render() }
                END -> finish(false)
                LOCK -> finish(true)
                EXTEND -> extend()
                BEGIN -> if(!finishing && m.state.value.phase==Phase.IDLE) {
                    val p=intent.getStringExtra("purpose").orEmpty(); val n=intent.getIntExtra("minutes",10)
                    if(p.isNotBlank() && n in 1..180) { m.start(p,n); handledExpiry=false; render() }
                }
                START -> { log.log("MONITOR_START","用户手动启动"); if(ScreenStateMonitor(this@SessionService).unlocked) { m.resume(); render() } }
                null -> { log.log("STICKY_RESTART","系统重建；未结束旧记录已按中断归档，不恢复旧计时"); fallback("监听已重建，旧会话如有中断已归档，请打开会话日志检查") }
            }
        }
        return START_STICKY
    }
    private fun extend() {
        if(finishing || m.state.value.phase!=Phase.EXPIRED || m.state.value.extensions>=SessionState.MAX_EXTENSIONS) return
        m.extend(); handledExpiry=false; notifications.clearAlert(); render()
    }
    private fun screenEvent(action:String) {
        log.log(action.substringAfterLast('.'))
        when(action) {
            Intent.ACTION_SCREEN_OFF -> {
                notifications.clearLiveCountdown()
                lockCheck?.cancel()
                val id=m.state.value.id
                m.pause(); m.interruptPrompt("熄屏时尚未开始会话")
                overlay.hide(); lastPresent=-10_000
                if(keyguard.isKeyguardLocked) confirmedLock(id)
                else {
                    log.log("SCREEN_OFF_ONLY","尚未确认 keyguard 锁定，短暂暂停并进行有界检查")
                    lockCheck=scope.launch {
                        for(wait in listOf(150L,350L,700L,1000L)) {
                            delay(wait)
                            if(ScreenStateMonitor(this@SessionService).unlocked) break
                            if(keyguard.isKeyguardLocked) { confirmedLock(id); return@launch }
                        }
                    }
                }
            }
            Intent.ACTION_SCREEN_ON -> {
                lockCheck?.cancel()
                if(keyguard.isKeyguardLocked) confirmedLock(m.state.value.id)
            }
            Intent.ACTION_USER_PRESENT -> {
                lockCheck?.cancel()
                val now=SystemClock.elapsedRealtime()
                if(now-lastPresent<700 || !ScreenStateMonitor(this).unlocked) { log.log("UNLOCK_IGNORED","重复事件或仍锁定"); return }
                lastPresent=now; lastFallback=""; overlay.resetDismissed()
                afterUnlock()
            }
        }
    }
    private fun confirmedLock(expectedId:String) {
        log.log("LOCK_CONFIRMED","已查询确认系统 keyguard 锁定")
        ownLockRecord?.let { id -> m.noteEventFor(id,"系统锁定已确认","keyguardLocked=true"); ownLockRecord=null }
        val s=m.state.value
        if(s.id==expectedId && s.phase!=Phase.IDLE && !finishing) {
            val reason=if(s.remaining(SystemClock.elapsedRealtime())>0) EndReason.SCREEN_LOCKED else EndReason.TIMEOUT_SCREEN_LOCKED
            finish(false,reason,"系统 keyguard 已确认；不判定目的是否完成，也不推测是否为电源键或系统自动锁定")
        }
    }
    private fun afterUnlock() {
        if(finishing) { pendingUnlock=true; return }
        if(suppressed) { log.log("UNLOCK_SUPPRESSED","系统设置引导中"); return }
        if(m.state.value.phase==Phase.IDLE) overlay.input() else { m.resume(); render() }
    }
    private fun checkPermissions() {
        val permissions=PermissionManager(this).summary()
        if(permissions!=lastPermissions) {
            log.log("PERMISSION",permissions); m.noteEvent("权限状态",permissions)
            lastPermissions=permissions; lastFallback=""
        }
    }
    private fun fallback(text:String) {
        if(text!=lastFallback) { lastFallback=text; m.noteEvent("通知/首页降级",text); notifications.alert(text) }
    }
    private fun render() {
        val s=m.state.value
        if (suppressed || !ScreenStateMonitor(this).unlocked) {
            notifications.clearLiveCountdown()
            return
        }
        if (s.phase == Phase.RUNNING && !finishing && notifications.showLiveCountdown(s)) {
            if (overlay.hasWindow()) overlay.hide()
            return
        }
        if (s.phase != Phase.RUNNING) notifications.clearLiveCountdown()
        if(s.phase==Phase.EXPIRED && !handledExpiry) {
            handledExpiry=true
            notifications.alert("时间到了，你原本打算做的事情完成了吗？点击管理会话")
            if(m.options.value.vibrate) runCatching {
                getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0,350,180,350),-1))
            }.onFailure { log.log("VIBRATE_ERROR",it.toString()); m.noteEvent("震动失败",it.toString()) }
            m.noteEvent("到时提醒","已请求通知/悬浮窗；延期 ${s.extensions}/${SessionState.MAX_EXTENSIONS}")
            if(m.options.value.autoLock && s.extensions>=SessionState.MAX_EXTENSIONS) { finish(true,EndReason.AUTO_TIMEOUT); return }
        }
        if(!PermissionManager(this).overlay || !m.options.value.overlay) {
            m.interruptPrompt("悬浮窗不可用或已关闭"); overlay.hide()
            if(s.phase!=Phase.IDLE) fallback("悬浮窗不可用，请打开应用查看会话及剩余时间")
        } else overlay.render(s)
    }
    private fun finish(lock:Boolean,reason:EndReason=EndReason.USER_FINISHED,note:String="",selectedMinutes:Int?=null,stopAfter:Boolean=false) {
        if(finishing) return
        finishing=true
        scope.launch {
            try {
                notifications.clearLiveCountdown()
                overlay.hide()
                val id=m.end(reason,note,selectedMinutes)
                notifications.clearAlert(); handledExpiry=false
                if(lock) {
                    val result=LockScreenManager(this@SessionService).lock()
                    val requested=result.requested
                    if(id!=null) m.noteEventFor(id,if(requested) "锁屏请求已发出" else "锁屏失败/权限不足","方式=无障碍锁屏；${result.message}")
                    if(requested) ownLockRecord=id
                    else notifications.alert("会话已结束；${result.message}")
                }
            } catch(e:Exception) { log.log("END_ERROR",e.toString()); notifications.alert("会话记录保存失败，未继续自动锁屏，请查看会话日志") }
            finally {
                finishing=false
                if(stopAfter) { m.running.value=false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                else if(pendingUnlock && ScreenStateMonitor(this@SessionService).unlocked) { pendingUnlock=false; afterUnlock() }
            }
        }
    }
    override fun onConfigurationChanged(newConfig:Configuration) {
        super.onConfigurationChanged(newConfig); m.interruptPrompt("屏幕配置变化，输入窗口关闭"); overlay.configurationChanged(); render()
    }
    override fun onTaskRemoved(rootIntent:Intent?) { m.noteEvent("最近任务移除","系统仍可能终止服务"); m.checkpoint(); super.onTaskRemoved(rootIntent) }
    override fun onDestroy() {
        alive=false; lockCheck?.cancel()
        m.endInBackground(EndReason.SERVICE_INTERRUPTED,"收到 Service.onDestroy；没有更多证据判断具体终止原因")
        if(registered) unregisterReceiver(receiver)
        runCatching { getSystemService(android.app.AppOpsManager::class.java).stopWatchingMode(appOpsWatcher) }
        notifications.clearLiveCountdown()
        overlay.hide(); m.running.value=false; scope.cancel(); log.log("SERVICE_DESTROY","服务销毁；系统强杀未必有此回调")
        super.onDestroy()
    }
}
