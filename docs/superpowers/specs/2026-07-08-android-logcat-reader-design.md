# Android Logcat Reader — Design

**Date:** 2026-07-08
**Status:** Approved, ready for implementation planning

## Summary

A native Android app that reads the device's system-wide logcat and lets the user
filter it by app/process and by log level, with free-text search, pause/resume/clear,
color-coded severity, and export/share. Built in Kotlin with Jetpack Compose and
Material 3, targeting Android 15.

## Goals

- Live-stream the full device logcat inside a modern, Material 3 UI.
- Filter by app/process, by log level, and by free-text search — all applied instantly.
- Pause/resume the stream, clear the buffer, and toggle autoscroll.
- Export the current (filtered) log to a `.txt` file and share it.
- Color-code lines by severity for fast scanning.

## Non-Goals (v1)

- No remote/over-network log collection — device-local only.
- No root-based access path (ADB-grant only; see Access Model).
- No log persistence across app restarts / no historical database.
- No crash-reporting or analytics backend.

## Access Model (critical constraint)

Reading the system-wide logcat requires `android.permission.READ_LOGS`, which is a
`signature|privileged` permission. A normally-installed app cannot be granted it at
runtime. This app uses the **ADB one-time grant** approach:

```
adb shell pm grant com.<package> android.permission.READ_LOGS
```

The grant survives reboots and persists until the app is uninstalled. This requirement
will be stated explicitly in the README and the Play Store listing. Root is **not**
supported in v1.

If the permission is not held, the app shows a **SetupScreen** with the exact command,
a copy button, step-by-step instructions, and a "Re-check" action, rather than the log view.

## Platform / Build Targets

- **Language / UI:** Kotlin + Jetpack Compose + Material 3 (Material You dynamic color,
  light/dark following the system).
- **minSdk:** 35 (Android 15 only — explicit product decision).
- **targetSdk / compileSdk:** 35.
- Single-activity architecture, MVVM.

## Architecture

```
┌─ UI (Compose, Material 3) ───────────────────────┐
│  LogScreen · FilterBar · LogList · SetupScreen    │
└───────────────▲──────────────────────────────────┘
                │ StateFlow<UiState>
┌─ ViewModel (LogViewModel) ───────────────────────┐
│  holds filter state, exposes filtered stream      │
└───────────────▲──────────────────────────────────┘
                │
┌─ Domain / Data ──────────────────────────────────┐
│  LogcatSource     → spawns `logcat`, emits lines  │
│  LogParser        → String → LogEntry             │
│  LogBuffer        → bounded ring buffer (10k)     │
│  PackageResolver  → PID → app label/package       │
│  PermissionChecker→ is READ_LOGS granted?         │
│  LogExporter      → filtered buffer → .txt/share  │
└──────────────────────────────────────────────────┘
```

Each component has a single responsibility and a narrow interface, so parsing, buffering,
and filtering are unit-testable on the JVM without a device/emulator.

### Components

- **LogcatSource** — runs `logcat -v threadtime` via `ProcessBuilder` on
  `Dispatchers.IO`, reading stdout line-by-line and emitting raw strings as a `Flow`.
  Owns process lifecycle (start/stop), surfaces failures as a sealed error type.
- **LogParser** — converts a `threadtime`-format line into a structured
  `LogEntry(timestamp, pid, tid, level, tag, message)`. Malformed lines are handled
  gracefully (retained as raw message with `level = UNKNOWN`), never crash the stream.
- **LogBuffer** — bounded ring buffer, capacity 10,000 entries, evicts oldest on overflow.
  Backs the reactive stream to the UI.
- **PackageResolver** — maps a PID to an app: reads `/proc/<pid>/cmdline` for the process
  name (normally the package) and cross-references `PackageManager` for the human-readable
  label + icon; caches results. On Android 15 some `/proc` entries may be restricted — when
  a PID cannot be resolved, the UI falls back to showing the raw PID and tag.
- **PermissionChecker** — probes access by running `logcat -t 1`; a permission failure
  routes the app to SetupScreen.
- **LogExporter** — writes the current filtered buffer to a `.txt` file and hands it to
  the Android share sheet via `FileProvider`.

## Data Flow

1. `LogcatSource` streams stdout lines → `LogParser` → `LogEntry`.
2. Entries append to `LogBuffer` (ring buffer, oldest evicted at 10k).
3. `LogViewModel` `combine`s `buffer + activeFilters` to derive the visible list, so any
   filter or search change re-derives instantly with **no process restart** (the payoff of
   the hybrid approach).

### Filter model

`LogFilter(minLevel, selectedPids, searchText)` — all filtering is in-app:

- **Level:** dropdown V → D → I → W → E → F (minimum-level semantics).
- **App / process:** picker populated from PIDs actually observed in the stream, resolved
  to app labels where possible (raw PID fallback otherwise).
- **Search:** substring match over tag + message.

Color-coding maps each level to a Material-themed severity color that adapts to light/dark.

## First-Run, Permissions & Error Handling

- On launch, `PermissionChecker` runs `logcat -t 1`; on permission failure (or permission
  not held) the app shows **SetupScreen** instead of the log view.
- **SetupScreen:** displays the exact `adb shell pm grant ...` command with a copy button,
  step-by-step instructions, and a "Re-check" button that flips to the log view once granted.
- **Runtime failures** (process dies, device quirk) surface as a Material snackbar/banner —
  never a silent hang.
- **Pause/Resume** suspends/resumes buffer appends; **Clear** empties the buffer; an
  **autoscroll** toggle controls follow-tail behavior.

## Testing Strategy

Built test-first (following the TDD workflow).

- **Unit (JVM, no device):**
  - `LogParser` against real `threadtime` sample lines, including malformed input.
  - `LogBuffer` eviction and capacity behavior.
  - `LogFilter` across level / PID / search combinations.
  - `LogExporter` output format.
- **Instrumented (light):**
  - Permission-denied → SetupScreen routing.
  - Basic Compose UI smoke test of the log list + filter bar.

## Open Questions / Future (post-v1)

- Optional root path (`su -c logcat`) as a fallback for rooted devices.
- Persistent log sessions / on-device history.
- Configurable buffer size and additional logcat buffers (radio, events, crash).
