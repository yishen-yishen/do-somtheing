# Android 16 / ColorOS 16 兼容性与边界

## 官方机制与选择

1. `ACTION_USER_PRESENT` 表示唤醒后用户已存在（如 keyguard 消失）。前台服务通过动态 BroadcastReceiver 接收，仅订阅三个受保护系统 action。Android 13+ 使用 RECEIVER_EXPORTED，以接收来自特权系统组件而非仅 system_server UID 的广播；不接收任何自定义或不受保护的命令广播。`SCREEN_ON` 只记日志，绝不等同于成功解锁。`SCREEN_OFF` 隐藏所有窗口并先保存时长；确认 keyguard 锁定后按锁屏结束归档，未确认时暂时暂停；重复解锁事件以时间去重和单窗口/单会话状态机兜底。无安全锁屏的设备未必发出相同解锁事件，可用首页手动开始。
2. 普通应用不能替换系统身份认证，也不能保证每次解锁都收到广播。进程不在时动态接收器不存在；广播不是历史消息队列。
3. 用户在可见 Activity 中主动启动 `specialUse` 前台服务。用途是持续的跨应用数字自控提醒与解锁监听，无法归类为位置、数据同步或媒体服务，也不适合延迟作业。因此明确声明 `FOREGROUND_SERVICE_SPECIAL_USE` 及具体 subtype，不冒充其他类型。若未来上架 Google Play，须按当时的前台服务政策申报并接受审核，代码声明不等于通过审核。
4. Android 12+ 限制后台启动前台服务；Android 15+ 对持有悬浮窗权限的后台启动豁免进一步要求已有可见悬浮窗。本应用不将 USER_PRESENT 当作后台启动服务的豁免，不从广播启动 Activity，不依赖此豁免拉活。运行中的服务才接收解锁事件。
5. Android 13+ 请求通知运行时权限。用户拒绝后前台服务仍有系统任务管理入口，但普通提醒通知可能不显示；应用界面明确显示降级不可用。
6. `TYPE_APPLICATION_OVERLAY` 位于普通应用之上，低于关键系统窗口。系统或其他应用可以隐藏悬浮窗、拒绝触摸或改变其位置。授权失效、addView/updateViewLayout/removeView 失败会记录日志，不伪造成功。
7. 进入本应用提供的系统设置和文档导出入口之前隐藏全部窗口，返回时恢复。无障碍服务只用于锁屏，不订阅页面事件、不读取窗口内容，因此不能检测用户从其他路径打开的所有系统敏感页面；依赖系统窗口隔离/隐藏机制，并提供关闭窗口和系统撤权方式。普通应用无法无条件识别全部紧急场景，不能承诺绝无叠加；应在目标机上验证紧急呼叫和系统安全页面。不要把它当成强制限制工具。
8. 仅通过用户启用的无障碍服务执行 `GLOBAL_ACTION_LOCK_SCREEN`。未启用、未连接、动作不可用或调用失败时提示手动锁屏。设备管理员实现、策略资源、接收器和授权声明均已移除。无障碍方式的指纹解锁体验仍需 ColorOS 真机验证，系统其他强认证规则继续有效。
9. 没有后台精确闹钟：亮屏使用时按单调时钟计算，确认锁屏即结束会话。系统调度推迟时，UI 下一次刷新正确计算剩余时间，强提醒和自动锁屏的送达时刻仍可能延迟。

## OPPO / ColorOS 16

设备、地区、系统更新可能改变后台、自启动、电池和悬浮窗规则。设置包含权限授权、后台保活、快捷使用时长三个二级页及首页开关；提供 Android 官方“应用信息”“电池优化列表”“悬浮窗权限”“应用通知”“无障碍”入口。无法打开时回退系统设置并提示手动搜索。没有写死 OPPO 私有组件路径，不默认要求关闭所有电池优化。

建议先保留默认系统设置执行真机清单，导出服务生命周期和解锁日志。如果发现系统终止服务，再针对本应用检查后台活动、自启动、耗电管理和最近任务保留设置；实际菜单以目标机为准。这些设置仍无法保证永久存活。用户通过系统任务管理停止、强行停止或撤权后需要手动重新进入应用检查状态。

## 已知限制与后续方向

- 当前环境没有连接 Android 手机；构建成功不能替代 OPPO 真机验收。
- 进程中断在重建时归档，优先采用系统退出报告；使用/剩余时长来自末次快照并标记估算，检查点误差见 README。
- 没有声明开机启动服务：开机仅通知提醒，通知受授权与 OEM 策略约束。
- 锁屏确认是有条件的 keyguard 状态采样；没有事件就不会输出已确认。
- 调试日志是有界文本；独立会话历史保存在 SQLite，不受调试开关/清空影响。系统突然杀进程可能丢失最后尚未提交的写入，异常记录使用末次快照并标记估算；复制/导出可能包含隐私。
- 原生窗口样式以系统能力验证为主；可后续引入具有完整 Lifecycle/SavedState owner 的 Compose 悬浮窗以统一视觉。
- 可增加配置变更时输入草稿保留、通知中的延期快捷操作、更加完善的设备自动化回归和日志分级。现阶段输入窗旋转后关闭，手动测试可重新打开；运行中的会话不受旋转影响。
- 倒计时详情页每秒按同一单调时钟截止时间刷新，允许操作卡片外的其他 App；输入页和到时提醒仍拦截普通应用区域。
- 通过 `ActivityManager.AppTask.setExcludeFromRecents` 仅设置本应用任务卡片的隐藏标志，不移除任务、不结束服务，不保证 OEM 清理或系统终止不会发生。该选项默认关闭，用户可恢复卡片。模拟器上退到桌面后隐藏生效；直接从当前前台页面进入多任务仍可能出现当前页面快照，厂商桌面表现需实测。

## 官方参考

- [Intent.ACTION_USER_PRESENT](https://developer.android.com/reference/android/content/Intent#ACTION_USER_PRESENT)
- [前台服务类型与 specialUse](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use)
- [后台启动前台服务限制](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Android 15 前台服务行为变化](https://developer.android.com/about/versions/15/behavior-changes-15#fgs)
- [Android 16 前台服务变化](https://developer.android.com/develop/background-work/services/fgs/changes#android-16)
- [TYPE_APPLICATION_OVERLAY](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#TYPE_APPLICATION_OVERLAY)
- [AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#GLOBAL_ACTION_LOCK_SCREEN)

- [系统广播接收器导出标志](https://developer.android.com/develop/background-work/background-tasks/broadcasts)
