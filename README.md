# 你要干啥

简体中文 · [English](README.en.md)

**每次解锁手机，先问自己一句：你要干啥？**

本来只想回个消息，回过神却刷了半小时。「你要干啥」是一款 Android 数字健康工具，帮助你带着明确的目的使用手机，及时放下手机，并回顾自己的使用习惯。

[下载 APK（GitHub Releases）](https://github.com/yishen-yishen/do-somtheing/releases) · Android 12 及以上

## 主要功能

- **解锁提醒**：正常解锁手机后，弹出目的输入框。填写这次要做的事和预计用时，也可以跳过本次填写或直接锁屏。
- **跨 App 倒计时**：在手机桌面或其他 App 上显示使用目的、剩余时间和环形进度。悬浮小窗可拖动，点击可查看会话详情。
- **OPPO 流体云**：在支持实时通知的 OPPO Android 16 设备上，优先尝试通过系统状态栏胶囊显示倒计时。其他设备使用悬浮小窗。
- **自定义快捷选项**：默认时长为 5、10、30、60 分钟，可调整为 2～6 项。最多添加 6 个快捷目的，每项最多 8 个字，最近点选的目的会优先展示。
- **到时提醒与锁屏**：时间到后震动提醒，可以结束使用并锁屏、关闭提醒并结束，或延期一次（5 分钟）。提前锁屏也会结束当前会话。
- **会话记录与统计**：查看目的、实际使用时长、结束时剩余时间、延期次数和结束方式。支持按天、周、月、季度、年汇总相同目的的使用次数和时长，可排除未填写目的的记录。

## 运行截图

| 解锁后填写目的 | 跨 App 悬浮倒计时 | 会话日志 |
| :---: | :---: | :---: |
| <img src="docs/demo/purpose.png" alt="解锁后目的输入界面" width="240"> | <img src="docs/demo/countdown.png" alt="桌面的目的与倒计时悬浮小窗" width="240"> | <img src="docs/demo/history.png" alt="会话日志明细" width="240"> |
| 写下本次目的，选择预计用时 | 随时查看目的和剩余时间 | 查看实际用时、剩余时间和结束方式 |

截图来自 0.0.1-beta 模拟器演示。0.0.1 新增会话统计与 OPPO 流体云支持。流体云的显示效果随设备和系统版本而异。

## 演示视频

[<img src="docs/demo/cover.png" alt="点击观看演示视频" width="320">](docs/demo/demo.mp4)

[观看 / 下载 26 秒竖屏演示视频（MP4）](docs/demo/demo.mp4)

## 安装与使用

1. 从 [GitHub Releases](https://github.com/yishen-yishen/do-somtheing/releases) 下载已签名的 APK，在 Android 12 或更新版本的手机上安装。
2. 打开「设置 → 权限授权」，允许悬浮窗和无障碍锁屏，建议同时开启通知。
3. 回到首页点击「启动监听」。之后正常解锁就会出现目的输入框，也可在首页直接开始会话或手动测试悬浮窗。
4. 填写目的并选择时长，点击「开始使用」。完成事情后，可以主动结束或锁屏。
5. 打开「会话日志」，查看使用明细，或者选择合适的时间维度汇总统计。

OPPO 用户可在「设置 → 权限授权」中管理实时倒计时的系统设置。若手机在后台停止监听，重新打开应用，检查权限和监听状态；必要时检查系统的后台活动和电池管理设置。

## 权限与隐私

- **悬浮窗**用于解锁提醒和倒计时显示。
- **无障碍服务**仅用于调用系统锁屏动作，不读取屏幕内容或模拟点击。
- **通知**用于显示监听状态、到时提醒和受支持设备的实时倒计时。
- **本地数据**包括目的和会话记录。应用无需账号或联网，调试日志默认关闭。清除应用数据或卸载会删除本地记录。

---

## 开发者指南

### 技术栈与环境

- Kotlin、Jetpack Compose / Material 3
- DataStore（设置）、SQLite（会话历史）
- Android Studio、Gradle Wrapper、JDK 21
- Android SDK Platform 36、Build Tools 36.0.0
- 最低 Android 12（API 31），compile / target SDK 36
- 应用 ID：`com.mdashen.niyaogansha`

### 本地运行

在 Android Studio 中打开仓库根目录，完成 Gradle Sync，连接 Android 手机或启动模拟器，选择 `app` 运行配置，点击 Run。

也可以从项目根目录执行以下命令（Windows 使用 `gradlew.bat`）。

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
```

Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。构建 Release APK 使用 `./gradlew :app:assembleRelease`，正式发布需使用自己的签名密钥，持续更新时应保持签名一致。

### 项目结构

源码位于 `app/src/main/java/com/mdashen/niyaogansha/`。

| 目录 | 职责 |
| --- | --- |
| `ui/` | 首页、设置、会话日志 |
| `overlay/` | 目的输入弹窗、倒计时和到时提醒 |
| `service/` | 前台监听服务、实时通知 |
| `session/` | 会话状态、计时、历史记录和统计 |
| `data/` | 用户设置与快捷选项 |
| `system/`、`accessibility/` | 权限状态、屏幕状态与系统锁屏 |

更多开发资料：[更新记录](docs/CHANGELOG.md) · [设备兼容性](docs/COMPATIBILITY.md) · [真机测试清单](docs/DEVICE_TEST_CHECKLIST.md)

作者：yishen@mdashen.com
