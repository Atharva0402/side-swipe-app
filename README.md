# Side-Swipe

**Side-Swipe** is a Flutter + native Android utility that adds a thin, unobtrusive gesture strip at the bottom of your screen. Swiping left or right on the strip instantly switches back to your previously used application—bringing iOS-style / gesture-bar quick-switching to Android without requiring root access.

## Features

- **Bottom Gesture Overlay Strip**: A 32dp-tall transparent `WindowManager` overlay anchored to the bottom of the screen with a subtle centered 48dp × 3dp translucent indicator pill.
- **Horizontal Swipe Quick-Switch**: Detects horizontal flings (left or right) and immediately launches your previous foreground app, toggling back and forth on consecutive swipes.
- **Recent Apps Fallback**: Automatically falls back to Android's `GLOBAL_ACTION_RECENTS` via `AccessibilityService` if no previous app is recorded.
- **Dual Foreground App Tracking**: Combines `AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED` events with periodic `UsageStatsManager` event queries (15-minute lookback) while filtering out `com.android.systemui`, the default home launcher, and Side-Swipe itself.
- **Material 3 Settings UI**:
  - Light & dark theme support following system settings.
  - Live permission status cards that auto-refresh when returning from Android System Settings (`WidgetsBindingObserver`).
  - Service toggle gated until all required permissions are granted.
- **Persistent Foreground Service**: Runs as a `specialUse` foreground service (Android 14+ compatible) with a low-priority notification and a quick **Stop Service** action.

## Architecture

Side-Swipe uses a Flutter UI paired with native Kotlin Android services connected via a `MethodChannel` (`com.example.side_swipe/gesture_service`):

| Component | Path | Responsibility |
| --- | --- | --- |
| **Flutter UI** | [`lib/main.dart`](lib/main.dart) | Material 3 `SettingsScreen` for checking/requesting permissions, toggling the overlay service, and displaying device notes. |
| **MethodChannel Bridge** | [`MainActivity.kt`](android/app/src/main/kotlin/com/example/side_swipe/MainActivity.kt) | Handles `MethodChannel` calls for permission checks, system settings intents, and starting/stopping `OverlayService`. |
| **Overlay Service** | [`OverlayService.kt`](android/app/src/main/kotlin/com/example/side_swipe/OverlayService.kt) | Foreground service that attaches the bottom gesture bar, processes horizontal flings via `GestureDetector`, and polls `AppTracker` every 1 second. |
| **Accessibility Service** | [`MyAccessibilityService.kt`](android/app/src/main/kotlin/com/example/side_swipe/MyAccessibilityService.kt) | Listens for `TYPE_WINDOW_STATE_CHANGED` to update foreground app history and provides `GLOBAL_ACTION_RECENTS` fallback. |
| **App Tracker** | [`AppTracker.kt`](android/app/src/main/kotlin/com/example/side_swipe/AppTracker.kt) | Maintains `currentApp` and `previousApp` state using Accessibility events and `UsageStatsManager`, and executes the app-switch intent. |

## Requirements & Permissions

- **Platform**: Android 10+ (`minSdk = 29`, `targetSdk = 34`, `compileSdk = 34`)
- **Required Runtime Permissions** (guided inside the app):
  1. **Draw Over Other Apps** (`SYSTEM_ALERT_WINDOW`) — renders the bottom gesture strip across all apps.
  2. **Accessibility Service** (`BIND_ACCESSIBILITY_SERVICE`) — tracks window state changes and provides the Recent Apps fallback.
  3. **Usage Access** (`PACKAGE_USAGE_STATS`) — queries recent foreground app transitions without root.
- **Additional Manifest Permissions**: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`.

### Device-Specific Notes (Android 10 & Vivo Funtouch OS 10)

- On **Vivo Funtouch OS**, you may need to grant **Background pop-up** or **Floating window** permissions in **iManager** or **App Info**.
- Disable battery optimization for **Side-Swipe** so the system does not kill the overlay service while switching apps.

## Getting Started

1. **Install dependencies**:
   ```bash
   flutter pub get
   ```
2. **Run on a connected Android device** (API 29+):
   ```bash
   flutter run
   ```
3. **Run tests**:
   ```bash
   flutter test
   ```
4. **Setup on device**:
   - Open **Side-Swipe**, grant **Draw Over Other Apps**, **Accessibility Service**, and **Usage Access**.
   - Toggle **Gesture Overlay Strip** on, then swipe left or right along the bottom indicator pill to switch between recent apps.
