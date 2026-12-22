# 你要干啥 · What Are You Here to Do?

[简体中文](README.md) · English

**Before using your phone, ask yourself what you picked it up to do.**

Ever unlocked your phone to reply to a message, only to spend half an hour scrolling? This Android digital wellbeing app helps you use your phone with a clear purpose, put it down when you're done, and reflect on your habits.

[Download APK (GitHub Releases)](https://github.com/yishen-yishen/do-somtheing/releases) · Android 12 or later

## Features

- **Unlock prompt:** After unlocking your phone, enter what you intend to do and how long you plan to spend. You can also skip the prompt or lock your phone again.
- **Floating countdown:** Keep your purpose, remaining time, and progress visible across apps. Drag the floating timer to move it, or tap it to view session details.
- **OPPO Fluid Cloud:** On compatible OPPO devices running Android 16 with live notifications enabled, the app attempts to show the countdown in the system's status bar capsule. Other devices use the floating timer.
- **Custom shortcuts:** The default durations are 5, 10, 30, and 60 minutes. Choose two to six duration presets and up to six purpose shortcuts, with a maximum of eight characters per shortcut. Recently selected purposes appear first.
- **Time-up reminders and screen locking:** When time runs out, the app vibrates. End the session and lock the screen, dismiss the reminder and finish, or extend the session once by five minutes. Locking your phone early ends the session too.
- **Session history and statistics:** Review your purpose, actual usage, remaining time at the end, extensions, and how each session ended. Summarize session counts and usage time by purpose, grouped by day, week, month, quarter, or year. You can exclude records with no purpose entered.

## Screenshots

| Enter a purpose | Floating countdown | Session history |
| :---: | :---: | :---: |
| <img src="docs/demo/purpose.png" alt="Purpose prompt after unlocking" width="240"> | <img src="docs/demo/countdown.png" alt="Floating purpose and countdown on the home screen" width="240"> | <img src="docs/demo/history.png" alt="Session history details" width="240"> |
| Set your purpose and planned duration | Keep your purpose and remaining time visible | Review time used, time left, and how the session ended |

These screenshots were captured during the 0.0.1-beta emulator demo. Session statistics and OPPO Fluid Cloud support were added in version 0.0.1. Live notification appearance varies by device and OS version.

## Demo video

[<img src="docs/demo/cover.png" alt="Click to watch the demo video" width="320">](docs/demo/demo.mp4)

[Watch / download the 26-second vertical demo (MP4)](docs/demo/demo.mp4)

## Install and get started

The app interface is in Simplified Chinese. The steps below include the labels you will see on screen.

1. Download the signed APK from [GitHub Releases](https://github.com/yishen-yishen/do-somtheing/releases) and install it on a phone running Android 12 or later.
2. Go to **Settings → Permissions** (设置 → 权限授权). Allow overlays and enable the accessibility service for screen locking. Notifications are recommended, too.
3. Return to the home screen and tap **Start monitoring** (启动监听). The purpose prompt appears after a normal unlock. You can also start a session from the home screen or preview the prompt manually.
4. Enter a purpose and select a duration, then tap **Start** (开始使用). When you finish your task, end the session or lock your phone.
5. Open **Session history** (会话日志) to review individual records or choose a time period for aggregated statistics.

OPPO users can manage the live countdown's system settings under **Settings → Permissions**. If the phone stops monitoring in the background, reopen the app and check its permissions and monitoring status. Check the system's background activity and battery settings if needed.

## Permissions and privacy

- **Overlay permission** enables the unlock prompt and floating countdown.
- **Accessibility** is used only to request a system screen lock. The service does not read screen contents or simulate taps.
- **Notifications** show monitoring status, time-up reminders, and live countdowns on supported devices.
- **Local data** includes your purposes and session history. The app works without an account or internet access, and debug logging is off by default. Clearing app data or uninstalling removes local records.

---

## Developer guide

### Technology stack and requirements

- Kotlin, Jetpack Compose / Material 3
- DataStore (settings), SQLite (session history)
- Android Studio, Gradle Wrapper, JDK 21
- Android SDK Platform 36, Build Tools 36.0.0
- Minimum Android 12 (API 31), compile / target SDK 36
- Application ID: `com.mdashen.niyaogansha`

### Build and run locally

Open the repository root in Android Studio, sync Gradle, connect a phone or start an emulator, select the `app` run configuration, and click Run.

You can also use the following commands from the repository root (use `gradlew.bat` on Windows).

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Build a release APK with `./gradlew :app:assembleRelease`. Production distribution requires your own signing key, which should remain consistent across releases.

### Project structure

Source code is located under `app/src/main/java/com/mdashen/niyaogansha/`.

| Directory | Responsibility |
| --- | --- |
| `ui/` | Home screen, settings, session history |
| `overlay/` | Purpose prompt, floating countdown, time-up reminder |
| `service/` | Foreground monitoring service and live notifications |
| `session/` | Session state, timing, history, statistics |
| `data/` | User settings and shortcuts |
| `system/`, `accessibility/` | Permissions, screen state, and system screen locking |

Further developer documentation (Chinese): [Changelog](docs/CHANGELOG.md) · [Device compatibility](docs/COMPATIBILITY.md) · [Device test checklist](docs/DEVICE_TEST_CHECKLIST.md)

Author: yishen@mdashen.com
