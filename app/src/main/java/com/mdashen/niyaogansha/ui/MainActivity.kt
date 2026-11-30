package com.mdashen.niyaogansha.ui

import android.Manifest
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import com.mdashen.niyaogansha.accessibility.LockAccessibilityService
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.mdashen.niyaogansha.R
import com.mdashen.niyaogansha.app
import com.mdashen.niyaogansha.data.Options
import com.mdashen.niyaogansha.data.DurationPresets
import com.mdashen.niyaogansha.service.SessionService
import com.mdashen.niyaogansha.session.*
import com.mdashen.niyaogansha.system.PermissionManager
import kotlinx.coroutines.delay

private val navigationTabs = listOf(
    "首页" to R.drawable.ic_nav_home,
    "设置" to R.drawable.ic_nav_settings,
    "会话日志" to R.drawable.ic_nav_history,
    "调试日志" to R.drawable.ic_nav_debug
)

class MainActivity : ComponentActivity() {
    private var revision by mutableIntStateOf(0)
    private var systemSettings=false
    private val notificationPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { revision++; app.logger.log("NOTIFICATION_PERMISSION", "结果=$it"); systemSettings=false; if(SessionService.alive) command(SessionService.RETURN) }
    private val export=registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        systemSettings=false; if(SessionService.alive) command(SessionService.RETURN)
        if(uri!=null) runCatching { requireNotNull(contentResolver.openOutputStream(uri)) { "无法打开输出文件" }.bufferedWriter().use { it.write(app.logger.lines.value) } }
            .onSuccess { toast("日志已导出") }.onFailure { app.logger.log("EXPORT_ERROR",it.toString()); toast("导出失败") }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme=lightColorScheme(primary=Color(0xFF276B52), secondary=Color(0xFF697C50), background=Color(0xFFF8FAF5), surface=Color(0xFFF8FAF5))) {
                val ready by app.manager.ready.collectAsStateWithLifecycle()
                val state by app.manager.state.collectAsStateWithLifecycle()
                val options by app.manager.options.collectAsStateWithLifecycle()
                val running by app.manager.running.collectAsStateWithLifecycle()
                val records by app.manager.records.collectAsStateWithLifecycle()
                val recordCount by app.manager.recordCount.collectAsStateWithLifecycle()
                val historyError by app.manager.historyError.collectAsStateWithLifecycle()
                val loadingHistory by app.manager.loadingHistory.collectAsStateWithLifecycle()
                val logs by app.logger.lines.collectAsStateWithLifecycle()
                var tab by rememberSaveableIntState()
                val activeTab=if(tab==3 && (!ready || !options.debug)) 1 else tab
                LaunchedEffect(ready,options.debug,tab) { if(ready && !options.debug && tab==3) tab=1 }
                var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
                LaunchedEffect(Unit) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while(true) { now=SystemClock.elapsedRealtime(); delay(1000) } } }
                val accessibilityConnected by LockAccessibilityService.connected.collectAsStateWithLifecycle()
                val permissions=remember(revision,accessibilityConnected) { PermissionManager(this) }
                Scaffold(bottomBar = {
                    NavigationBar {
                        val visibleTabs = if (ready && options.debug) navigationTabs else navigationTabs.take(3)
                        visibleTabs.forEachIndexed { index, (label, icon) ->
                            NavigationBarItem(
                                selected = activeTab == index,
                                onClick = { tab = index },
                                icon = { Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp)) },
                                label = { Text(label) }
                            )
                        }
                    }
                }) { padding ->
                    if (activeTab==2) {
                        val summaryRevision by app.manager.summaryRevision.collectAsStateWithLifecycle()
                        SessionHistoryScreen(
                            records, recordCount, state, now, historyError, loadingHistory,
                            app.manager::loadMoreHistory, summaryRevision, app.manager::loadSummary,
                            Modifier.padding(padding)
                        )
                    } else if(activeTab==1) {
                        if(!ready) CircularProgressIndicator(Modifier.padding(padding).padding(22.dp))
                        else SettingsScreen(options,permissions,packageName,::systemPage,::notificationSettings,
                            app.manager::update, app.manager::updateQuickMinutes, app.manager::updateQuickPurposes, Modifier.padding(padding))
                    } else Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        Text(if(activeTab==0) "你要干啥" else "调试日志", style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
                        if(!ready) { CircularProgressIndicator(); return@Column }
                        when(activeTab) {
                            0 -> HomeScreen(state,now,running,permissions,options)
                            3 -> {
                                Text("日志仅保存在本机，包含输入的目的。导出前请检查隐私内容。",style=MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick={ getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("调试日志",logs)); toast("已复制") }) { Text("复制") }
                                    OutlinedButton(onClick={ suppress(); export.launch("你要干啥-日志.txt") }) { Text("导出") }
                                    OutlinedButton(onClick={app.logger.clear()}) { Text("清空") }
                                }
                                Text(logs.ifBlank { "暂无日志" },style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
    @Composable private fun HomeScreen(s:SessionState, now:Long, running:Boolean, p:PermissionManager, options:Options) {
        Text("拿起手机之前，给这段时间一个目的。",color=MaterialTheme.colorScheme.primary)
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(if(running) "● 监听运行中" else "○ 监听已停止",style=MaterialTheme.typography.titleLarge)
            Text("解锁监听：${if(running) "服务已注册（系统可能限制）" else "未注册"}")
            Text("悬浮窗：${if(p.overlay) "已授权" else "未授权"}")
            Text("无障碍锁屏：${if(p.accessibilityConnected) "已连接" else if(p.accessibilityEnabled) "已启用，等待连接" else "未启用"}")
            Text("通知：${if(p.notifications) "已开启" else "未开启，降级提醒受限"}")
        } }
        var missingPermissions by remember { mutableStateOf<List<String>>(emptyList()) }
        if(missingPermissions.isNotEmpty()) {
            AlertDialog(
                onDismissRequest={missingPermissions=emptyList()},
                title={Text("需要开启权限")},
                text={Text("尚未开启：${missingPermissions.joinToString("、")}。\n请先完成授权，返回后再次点击“启动监听”。")},
                confirmButton={TextButton(onClick={
                    // Recheck before navigating, since grants may change while the dialog is open.
                    val current=PermissionManager(this)
                    missingPermissions=emptyList()
                    when {
                        !current.overlay -> systemPage(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))
                        !current.accessibilityEnabled -> systemPage(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        else -> command(SessionService.START)
                    }
                }) { Text("去授权") }},
                dismissButton={TextButton(onClick={missingPermissions=emptyList()}) { Text("取消") }}
            )
        }
        Button(onClick={
            if(running) command(SessionService.STOP)
            else {
                val current=PermissionManager(this)
                missingPermissions=buildList {
                    if(!current.overlay) add("悬浮窗权限")
                    if(!current.accessibilityEnabled) add("无障碍锁屏")
                }
                if(missingPermissions.isEmpty()) command(SessionService.START)
            }
        },Modifier.fillMaxWidth()) { Text(if(running) "停止监听" else "启动监听") }
        OutlinedButton(onClick={command(SessionService.TEST)},Modifier.fillMaxWidth()) { Text(if(s.phase==Phase.PAUSED) "恢复会话 / 测试悬浮窗" else "手动测试目的输入悬浮窗") }
        if(s.phase==Phase.IDLE) {
            Text("开始一次有目的的使用",style=MaterialTheme.typography.titleLarge)
            PurposeForm(options, app.manager::selectQuickPurpose) { text,n -> command(SessionService.BEGIN) { putExtra("purpose",text); putExtra("minutes",n) } }
            Text("悬浮窗不可用时，可以在这里开始会话。",style=MaterialTheme.typography.bodySmall)
        } else {
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(s.purpose,style=MaterialTheme.typography.titleLarge)
                Text(formatTime(s.remaining(now)),style=MaterialTheme.typography.displayMedium,color=MaterialTheme.colorScheme.primary)
                Text(when(s.phase) { Phase.RUNNING->"计时中"; Phase.PAUSED->"暂未确认系统锁定，计时暂停"; Phase.EXPIRED->"时间到了，你原本打算做的事情完成了吗？"; else->"" })
                Text("已延期 ${s.extensions}/${SessionState.MAX_EXTENSIONS} 次")
                if(s.phase==Phase.EXPIRED && s.extensions<SessionState.MAX_EXTENSIONS) Button(onClick={command(SessionService.EXTEND)}) { Text("再给我 5 分钟") }
                OutlinedButton(onClick={command(SessionService.END)}) { Text("结束会话") }
                Button(onClick={command(SessionService.LOCK)}) { Text("结束使用并锁屏") }
            } }
        }
        Text("正常系统解锁后才会提示，单纯亮屏不会创建会话。系统强行停止应用后，请重新打开并启动监听。",style=MaterialTheme.typography.bodySmall)
    }
    private fun notificationSettings() {
        suppress()
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else systemPage(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
    }
    private fun command(action:String, extras: Intent.()->Unit = {}) {
        try {
            val intent=Intent(this,SessionService::class.java).setAction(action).apply(extras)
            // Every start originates from a visible Activity user action, never an unlock receiver.
            if(SessionService.alive) startService(intent) else startForegroundService(intent)
        } catch(e:Exception) { app.logger.log("SERVICE_START_ERROR",e.toString()); toast("服务启动失败，请查看日志") }
    }
    private fun suppress() { systemSettings=true; if(SessionService.alive) command(SessionService.HIDE) }
    private fun systemPage(intent:Intent) {
        suppress()
        try { startActivity(intent) } catch(e:Exception) {
            app.logger.log("SETTINGS_ERROR",e.toString())
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch(_:Exception) { toast("请手动打开系统设置并搜索本应用权限") }
        }
    }
    override fun onResume() {
        super.onResume(); revision++
        if(app.manager.ready.value) app.recentTaskVisibility.apply(app.manager.options.value.hideFromRecents)
        app.logger.log("PERMISSION",PermissionManager(this).summary())
        if(systemSettings) { systemSettings=false; if(SessionService.alive) command(SessionService.RETURN) }
    }
    private fun toast(text:String) = Toast.makeText(this,text,Toast.LENGTH_LONG).show()
}

@Composable private fun rememberSaveableIntState(): MutableIntState = androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PurposeForm(options: Options, onSelectPurpose: (Int, String) -> Unit, onStart: (String, Int) -> Unit) {
    val quickMinutes = options.quickMinutes
    val purposeOrder = remember(options.quickPurposes) { options.orderedPurposeIndices }
    var purpose by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var minutes by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(DurationPresets.initialMinutes(quickMinutes).toString()) }
    var error by remember { mutableStateOf(false) }
    OutlinedTextField(value=purpose,onValueChange={purpose=it.take(200)},label={Text("本次使用手机的目的")},isError=error && purpose.isBlank(),modifier=Modifier.fillMaxWidth())
    if (purposeOrder.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            purposeOrder.forEach { index ->
                val preset = options.quickPurposes[index]
                FilterChip(selected = purpose == preset, onClick = {
                    purpose = preset
                    onSelectPurpose(index, preset)
                }, label = { Text(preset, maxLines = 1) })
            }
        }
    }
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) { quickMinutes.forEach { n -> FilterChip(selected=minutes.toIntOrNull()==n,onClick={minutes=n.toString()},label={Text(DurationPresets.label(n))}) } }
    OutlinedTextField(value=minutes,onValueChange={minutes=it.take(3)},label={Text("预计时长（1～180 分钟）")},suffix={Text("分钟")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=error && (minutes.toIntOrNull() !in 1..180),modifier=Modifier.fillMaxWidth())
    Button(onClick={val n=minutes.toIntOrNull(); error=purpose.isBlank() || n==null || n !in 1..180; if(!error) onStart(purpose.trim(),n!!)},modifier=Modifier.fillMaxWidth()) { Text("开始使用") }
}
