# 无障碍锁屏

0.5.0，2026-11-24。App 只使用无障碍锁屏；设备管理员实现、授权入口、接收器、策略资源及 Manifest 声明已删除。旧锁屏方式配置升级时清除，历史会话及其他设置保留。

## 使用

1. 设置 → 权限授权。
2. 点击“无障碍锁屏：去开启”，在系统设置中找到“你要干啥 · 仅用于锁屏”并开启，按系统要求完成用户确认。若系统限制开启，请按本机的受限设置提示操作，不通过程序自动授权。
3. 返回应用，确认“已连接”。已启用但尚未连接时不能执行锁屏。
4. 点击“结束使用并锁屏”或“不干啥/锁屏”；也可直接在设置首页启用自动锁屏模式后等待唯一一次延期到时。所有入口共用无障碍锁屏。

服务仅调用 Android 的 `performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)`。不订阅无障碍页面事件；不请求窗口内容读取、模拟手势、截图、触摸探索或按键过滤能力，`isAccessibilityTool=false`，不冒充面向残障用户的辅助工具。不用无障碍监视其他 App、覆盖锁屏或自动开启监听。

无障碍未启用、未连接、系统未提供该动作、返回失败或抛出异常时，会话仍先正常结束并保存，随后提示手动锁屏，并将请求和失败原因写入会话日志。

仍以系统 Keyguard 状态确认实际锁定，接口返回成功只记录请求已接受。原有快捷时长、会话日志及延期上限不变。

## OPPO 验证

无障碍锁屏不保证任何时候都允许指纹。先使用密码正常解锁一次，再单独测试锁屏及指纹；系统重启、长时间未认证等条件仍可能要求密码。需在目标 ColorOS 16 / Android16 真机检查手动锁屏、自动锁屏、指纹/密码、服务关闭/断开和后台限制；本机模拟器不能证明 OPPO 的指纹行为。

参考：[无障碍锁屏动作](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#GLOBAL_ACTION_LOCK_SCREEN)、[用户启用与服务生命周期](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)。
