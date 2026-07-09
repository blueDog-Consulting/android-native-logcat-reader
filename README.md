# Logcat Reader

A native Android 15 app (Kotlin + Jetpack Compose + Material 3) that live-streams the
device logcat with filtering by app/process and log level, free-text search,
pause/resume/clear, color-coded severity, and export/share.

## Requirement: one-time ADB permission grant

Reading the full device logcat requires the `READ_LOGS` permission, which Android only
grants to system apps or via ADB. After installing, grant it once from a computer with
USB debugging enabled:

    adb shell pm grant dev.bluedog.androidmateriallogcat android.permission.READ_LOGS

The grant persists across reboots until the app is uninstalled. Until it is granted, the
app shows setup instructions instead of the log view.

### Android 15 consent prompt

On Android 15 (API 35) and later, the ADB grant alone is not sufficient: the first time the
app reads logs, the system shows an additional prompt — *"Allow this app to access all device
logs?"* — with **Allow one-time access** / **Don't allow**. Tap **Allow one-time access** to
start streaming. This is enforced by the OS per session, so the prompt can reappear on a later
launch.

## Build

    ./gradlew assembleDebug

## Test

    ./gradlew testDebugUnitTest            # JVM unit tests
    ./gradlew connectedDebugAndroidTest    # instrumented tests (device/emulator)

## License

Released under the [MIT License](LICENSE). Copyright (c) 2026 blueDog Consulting, LLC.
