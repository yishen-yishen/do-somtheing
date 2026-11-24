package com.example.niyaogansha.receiver

import android.content.*
import com.example.niyaogansha.app
import com.example.niyaogansha.service.Notifications

class UnlockReceiver(private val event: (String) -> Unit) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { intent.action?.let(event) }
}
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        context.app.logger.log("BOOT", "收到开机事件；未结束的会话在重建时按中断归档，请打开应用重新启动监听")
        Notifications(context).alert("手机已重启，请打开你要干啥并重新开启监听")
    }
}
