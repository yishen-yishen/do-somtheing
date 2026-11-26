# 你要干啥 · What Are You Here to Do?

[简体中文](README.md) · English

**Decide what you want to do when you unlock your phone.** Write down your purpose, choose a duration, and start a session. A floating timer keeps your purpose and remaining time visible while you use other apps.

## Install

Requires **Android 12 or later**. If an APK is available on this repository’s Releases page, you can download and install it. If there’s no APK yet, open the project in Android Studio, sync Gradle, connect a phone or start an emulator, and run the `app` configuration.

The app interface is in Simplified Chinese. The steps below include the labels you’ll see on screen.

## Get started

1. Go to **Settings → Permissions** (设置 → 权限授权). Allow overlays and enable the accessibility service for screen locking. Notifications are recommended for monitoring status and reminders.
2. Return to the home screen and tap **Start monitoring** (启动监听). Unlock your phone normally to see the purpose prompt. You can also start a session from the home screen or preview the prompt with **手动测试目的输入悬浮窗**.
3. Enter a purpose and select a duration. Drag the floating timer to move it, or tap it to view session details or end the session and lock the screen.
4. When time runs out, the app vibrates. You can end the session with or without locking the screen, or extend it once by five minutes. Locking your phone early also ends the session. Open **Session history** (会话日志) to see your purpose, time used, and how each session ended.

Under **Settings → Duration and purpose shortcuts** (设置 → 快捷时长与目的), you can customize durations and add up to six purpose shortcuts of eight characters each. The home screen and unlock prompt share these shortcuts. The most recently selected purpose appears first the next time you open the prompt.

## Permissions and privacy

- **Overlay permission** lets the app show the unlock prompt and timer over other apps.
- **Accessibility** is used only to request a system screen lock when you choose to lock. The service does not read screen contents.
- **Local data** includes your purposes and session history. The app works without an account or internet access. Debug logging is off by default and may include your purposes when enabled. Clearing app data or uninstalling removes these local records.

Some phones may stop monitoring in the background. If reminders stop appearing after you unlock, or after you restart your phone, open the app and check its permissions and monitoring status. See [device compatibility notes (Chinese)](docs/COMPATIBILITY.md) for details.

[Changelog (Chinese)](docs/CHANGELOG.md)
