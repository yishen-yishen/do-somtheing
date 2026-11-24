package com.example.niyaogansha.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.niyaogansha.data.DurationPresets
import com.example.niyaogansha.data.Options
import com.example.niyaogansha.system.PermissionManager
import com.example.niyaogansha.R

private enum class SettingsPage(val title:String) {
    // Keep OTHER only to restore saved state from 0.5.0; it now displays ROOT.
    ROOT("设置"), PERMISSIONS("权限授权"), BACKGROUND("后台保活"), DURATIONS("快捷使用时长"), OTHER("其他设置")
}

@Composable
internal fun SettingsScreen(
    options:Options, permissions:PermissionManager, packageName:String,
    onSystemPage:(Intent)->Unit, onNotifications:()->Unit,
    onUpdate:(Options)->Unit, onSaveDurations:suspend (List<Int>)->Unit,
    modifier:Modifier=Modifier
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
    val visiblePage=if(page==SettingsPage.OTHER) SettingsPage.ROOT else page
    BackHandler(enabled=visiblePage!=SettingsPage.ROOT) { page=SettingsPage.ROOT }
    key(visiblePage) {
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            if(visiblePage!=SettingsPage.ROOT) TextButton(
                onClick={page=SettingsPage.ROOT},modifier=Modifier.heightIn(min=48.dp),
                contentPadding=PaddingValues(horizontal=0.dp,vertical=8.dp)
            ) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_arrow_back),contentDescription=null,modifier=Modifier.width(24.dp).height(28.dp))
                    Text("返回设置",style=MaterialTheme.typography.titleMedium)
                }
            }
            Text(visiblePage.title,style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
            when(visiblePage) {
                SettingsPage.ROOT, SettingsPage.OTHER -> {
                    SettingsEntry("权限授权","悬浮窗、无障碍锁屏、通知") { page=SettingsPage.PERMISSIONS }
                    SettingsEntry("后台保活","后台活动、自启动和电池管理") { page=SettingsPage.BACKGROUND }
                    SettingsEntry("快捷使用时长",options.quickMinutes.joinToString(" · ",transform=DurationPresets::label)) { page=SettingsPage.DURATIONS }
                    HorizontalDivider()
                    SettingsToggle("自动锁屏模式",options.autoLock) { onUpdate(options.copy(autoLock=it)) }
                    Text("提醒模式到时只提醒。自动锁屏模式下，唯一一次延期结束后先保存会话，再使用无障碍服务锁屏；需服务已启用并连接。",style=MaterialTheme.typography.bodySmall)
                    SettingsToggle("到时震动",options.vibrate) { onUpdate(options.copy(vibrate=it)) }
                    SettingsToggle("显示全局悬浮窗",options.overlay) { onUpdate(options.copy(overlay=it)) }
                    SettingsToggle("记录调试日志（包括使用目的）",options.debug) { onUpdate(options.copy(debug=it)) }
                    Text("会话日志独立记录目的、时长和结束方式，不受调试开关或调试日志清空影响。",style=MaterialTheme.typography.bodySmall)
                }
                SettingsPage.PERMISSIONS -> {
                    Text("解锁提醒需要悬浮窗权限；锁屏仅使用无障碍服务。",style=MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick={onSystemPage(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))},Modifier.fillMaxWidth()) {
                        Text("无障碍锁屏：${if(permissions.accessibilityConnected) "已连接 · 管理" else if(permissions.accessibilityEnabled) "已启用 · 等待连接" else "去开启"}")
                    }
                    Text("在系统无障碍设置中选择“你要干啥 · 仅用于锁屏”并开启。仅调用系统锁屏动作，不读取页面、不模拟点击或手势；不可用时提示手动锁屏。",style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={onSystemPage(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))},Modifier.fillMaxWidth()) {
                        Text("悬浮窗：${if(permissions.overlay) "已授权 · 管理" else "去授权"}")
                    }
                    OutlinedButton(onClick=onNotifications,modifier=Modifier.fillMaxWidth()) {
                        Text("通知：${if(permissions.notifications) "已开启 · 管理" else "去开启"}")
                    }
                    Text("系统授权可随时撤销。指纹解锁效果由系统决定，需在本机验证。",style=MaterialTheme.typography.bodySmall)
                }
                SettingsPage.BACKGROUND -> {
                    Text("OPPO / ColorOS 后台运行",style=MaterialTheme.typography.titleLarge)
                    Text("在应用信息、电池管理或系统设置搜索中检查本应用的后台活动、自启动和耗电管理。菜单随设备和版本变化，请以本机为准。")
                    OutlinedButton(onClick={onSystemPage(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName")))},Modifier.fillMaxWidth()) { Text("打开应用信息") }
                    OutlinedButton(onClick={onSystemPage(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))},Modifier.fillMaxWidth()) { Text("打开电池设置") }
                    Text("先保留默认设置观察；发现系统终止服务后，再按需调整本应用的后台限制。",style=MaterialTheme.typography.bodySmall)
                    Text("这些设置无法保证进程始终存活。系统强行停止或清理应用后，请重新打开并启动监听。",style=MaterialTheme.typography.bodySmall)
                }
                SettingsPage.DURATIONS -> DurationPresetSettings(options.quickMinutes,onSaveDurations)
            }
        }
    }
}

@Composable
private fun SettingsEntry(title:String,description:String,onClick:()->Unit) {
    OutlinedCard(onClick=onClick,modifier=Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›",style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SettingsToggle(title:String,checked:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f).padding(end=12.dp))
        Switch(checked=checked,onCheckedChange=onChange)
    }
}
