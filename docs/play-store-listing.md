# Play Store Listing Notes

**Short description:** Live logcat viewer with app/process and level filters, search, and export.

**Full description — MUST include this paragraph:**

> Logcat Reader requires the READ_LOGS permission to display system-wide logs. Because
> Android restricts this permission, you must grant it once via ADB:
> `adb shell pm grant dev.bluedog.androidmateriallogcat android.permission.READ_LOGS`
> The app cannot read other apps' logs until this one-time step is completed.

**minSdk:** Android 15 (API 35).
