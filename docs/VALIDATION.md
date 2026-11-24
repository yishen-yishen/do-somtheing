# 构建与验证记录

本文件为 0.1.0 基线的历史记录。当前 0.3.0 的更新和验证见 [CHANGELOG.md](CHANGELOG.md)。

日期：2026-11-20（Asia/Shanghai）。此文件记录实际执行结果，不将源码能力推断为真机通过。

## 构建环境

- macOS arm64。
- Gradle Wrapper 8.13，附分发包 SHA-256 校验。
- Temurin JDK 21.0.13.1（在临时目录使用）；原 Android Studio JBR 25 与当前构建组合不兼容，未将其用于最终构建。
- Android Gradle Plugin 8.13.2、Kotlin 2.2.21。
- Android SDK Platform 36，Build Tools 36.0.0。
- minSdk 31、targetSdk 36、应用版本 0.1.0。

## 自动检查

- `assembleDebug`：最终成功，APK 与最终源码一致。
- `testDebugUnitTest`：8 项通过，0 失败/错误/跳过。
- `lintDebug`：最终通过，0 errors / 12 warnings。警告为固定依赖版本的更新提示、可选 KTX 写法及中文 MVP 的本地化提示；未通过 baseline 或忽略错误绕过检查。
- 已补充 Android 12+ 数据提取排除规则。
- `apksigner verify --verbose`：通过，APK Signature Scheme v2 签名有效。
- `aapt dump badging`：确认包名、minSdk=31、targetSdk=36、compileSdk=36、versionName=0.1.0；无 INTERNET 权限。

报告路径：

- `app/build/reports/tests/testDebugUnitTest/index.html`
- `app/build/test-results/testDebugUnitTest/TEST-com.mdashen.niyaogansha.session.SessionStateTest.xml`
- `app/build/reports/lint-results-debug.html`

## 设备验证范围

ADB 检查时没有连接物理手机。OPPO / ColorOS 16 的解锁广播送达率、后台服务生存、系统权限界面、指纹、键盘及实际锁屏效果均未声称通过。请使用 `DEVICE_TEST_CHECKLIST.md` 逐项验收并导出日志。

## 最终产物

- `delivery/niyaogansha-debug.apk`（约 27 MiB）。
- SHA-256：`61bfbc8427d5503af06faa68d844a7679e9afcf7072657a1f97a87f837ac3cb3`。
- 最终 Wrapper 命令 `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug` 返回 `BUILD SUCCESSFUL`。

## API 37 模拟器冒烟验证

使用全新任务专属 AVD `NiyaoSmoke`，非 OPPO；未修改原用户 AVD 数据。原默认 ADB 服务认证未生效，改用独立 5038 端口后连接正常。

实际通过：

- `adb install -r` 返回 `Success`。
- 主 Activity 冷启动返回 `Status: ok`，首次无权限状态可正常显示。
- 点击启动监听后记录 `SERVICE_CREATE`、`RECEIVER`，specialUse 服务运行成功。
- 使用模拟器 shell 授予悬浮窗和通知测试权限，手动测试输入窗成功显示，可填写目的 `Read` 和 1 分钟。授权 UI 本身仍待真机验证。
- 会话开始后切换桌面，全局小窗实际显示 `Read 00:23` 和进度条，截图已保留。
- 触发系统熄屏，收到 `SCREEN_OFF` 并暂停。keyguard 尚未确认锁定时记录 `SCREEN_OFF_ONLY`，没有伪造锁屏确认。

截图：`screenshots/home-api37.png`、`screenshots/purpose-api37.png`、`screenshots/countdown-api37.png`。

API 37 测试用于基本运行验证，不替代 API 36 / ColorOS 16 兼容性验收。

运行验证还发现并修复：解锁广播的动态接收器应允许特权系统组件发送受保护事件，因此改用 RECEIVER_EXPORTED；仍仅订阅 SCREEN_ON / SCREEN_OFF / USER_PRESENT 三个系统保护 action。修复后已重新完成构建、8 项单元测试及 Lint。

强行停止并手动重开后的首页实际保留 `Read` 会话、剩余 00:22、PAUSED 状态；监听未自行伪恢复。

- 修复后进行真实系统 PIN 解锁：19:24:57 熄屏并确认 keyguard 锁定；19:25:04 SCREEN_ON 无误恢复；19:25:28 收到 USER_PRESENT，原会话 RESUME，小窗重新显示，没有新建会话。截图 `screenshots/resumed-api37.png`。

- 到时实测：19:25:47 产生 TIMEOUT、TIMEOUT_ALERT 与 timeout 窗口，保留 `screenshots/timeout-api37.png`。点击延期后首页显示 05:00、延期 1/2 次；无需修改系统时间。
- 未授权管理员时点击“结束使用并锁屏”，先完成 END 持久化，再记录 LOCK_DENIED，没有崩溃或伪造锁屏成功。
- 两次延期后的自动锁屏全流程（需再等待两段 5 分钟）、ColorOS 后台稳定性、真机指纹/通知/设备管理员授权界面仍待设备清单验收。

- 管理员锁屏实测（临时模拟器使用 shell 激活管理员，非授权 UI 验收）：19:27:55 先记录 END 持久化完成，再发出 LOCK_REQUEST；19:27:56 收到 SCREEN_OFF 并实际查询确认 LOCK_CONFIRMED。证据见 `emulator-events.txt`，没有把请求发出当作已确认。

最后的源码修改后构建返回 `BUILD SUCCESSFUL in 6s`；8 项测试仍全通过，Lint 0 errors / 12 warnings，交付 APK 签名已再次验证。
