# Android Logcat Reader Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a native Android app that live-streams the device logcat and lets the user filter it by app/process and log level, with free-text search, pause/resume/clear, color-coded severity, and export/share.

**Architecture:** Single-activity Jetpack Compose (Material 3) app, MVVM. A `LogcatSource` spawns `logcat -v threadtime` and emits raw lines; `LogParser` structures them into `LogEntry`; a bounded `LogBuffer` (10k) holds them; `LogViewModel` combines the buffer with a `LogFilter` to derive the visible list reactively (all filtering in-app — the "hybrid" approach, so filter/search changes never restart the process). A `PermissionChecker` gates the app behind a `SetupScreen` when `READ_LOGS` isn't granted.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, kotlinx.coroutines (Flow/StateFlow), AndroidX Lifecycle ViewModel, FileProvider. Tests: JUnit4, kotlinx-coroutines-test, Turbine.

## Global Constraints

- **Package name:** `dev.logcatreader` (all source under `app/src/main/java/dev/logcatreader/`).
- **minSdk:** 35 · **targetSdk / compileSdk:** 35 (Android 15 only — explicit product decision).
- **Language / UI:** Kotlin + Jetpack Compose + Material 3 only. No XML layouts, no Views.
- **Log access:** ADB one-time grant of `android.permission.READ_LOGS`. No root path in v1.
- **Buffer cap:** 10,000 entries, ring-buffer (evict oldest).
- **logcat format:** always `logcat -v threadtime`.
- **All filtering is in-app** against the buffer; never restart the `logcat` process to change a filter.
- **TDD:** for every pure-logic component, write the failing test first. Commit after each task.

## File Structure

```
app/src/main/java/dev/logcatreader/
  MainActivity.kt                 # entry point; routes Setup vs Log by permission
  model/
    LogEntry.kt                   # LogEntry data class + LogLevel enum
    LogFilter.kt                  # filter criteria + matches()
  data/
    LogcatSource.kt               # interface + ProcessLogcatSource (spawns logcat)
    LogParser.kt                  # String -> LogEntry
    LogBuffer.kt                  # bounded ring buffer
    PermissionChecker.kt          # interface + ContextPermissionChecker
    PackageResolver.kt            # interface + ProcPackageResolver (PID -> AppInfo)
    LogExporter.kt                # filtered buffer -> .txt via FileProvider
  ui/
    LogViewModel.kt               # MVVM state holder
    theme/                        # Theme.kt, Color.kt, Type.kt (from template) + levelColor()
    SetupScreen.kt                # ADB-grant instructions
    LogScreen.kt                  # top bar + FilterBar + LogList
    FilterBar.kt                  # level dropdown, process picker, search field
    LogList.kt                    # LazyColumn of color-coded rows
app/src/main/res/xml/file_paths.xml
app/src/main/AndroidManifest.xml  # READ_LOGS permission + FileProvider
app/src/test/java/dev/logcatreader/     # JVM unit tests
app/src/androidTest/java/dev/logcatreader/  # instrumented tests
```

---

### Task 1: Scaffold the project

**Files:**
- Create: entire Gradle project via CLI at repo root.
- Modify: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/xml/file_paths.xml`

**Interfaces:**
- Consumes: nothing.
- Produces: a buildable Compose app with package `dev.logcatreader`, minSdk 35, `READ_LOGS` declared, a configured `FileProvider`, and the test dependencies later tasks rely on.

- [ ] **Step 1: Install the `android` CLI (Mac Apple Silicon)**

Run:
```bash
curl -fsSL https://dl.google.com/android/cli/latest/darwin_arm64/install.sh | bash
```
Then confirm: `android --version`. If `android` is not on PATH, open a new shell or add the printed install dir to PATH.

- [ ] **Step 2: Confirm the template name, then scaffold**

Run:
```bash
android create --list        # confirm "empty-activity" (Compose) template exists
cd /Users/jeremymeiss/Dev/apps/android-logcat-reader
android create empty-activity --name="Logcat Reader" --minSdk=35 --output=.
```
If the template writes the package as something else, rename the package to `dev.logcatreader` (move files under `app/src/main/java/dev/logcatreader/` and update `namespace`/`applicationId` in `app/build.gradle.kts`).

- [ ] **Step 3: Set SDK versions and add dependencies**

In `app/build.gradle.kts`, ensure the `android { }` block has:
```kotlin
namespace = "dev.logcatreader"
compileSdk = 35
defaultConfig {
    applicationId = "dev.logcatreader"
    minSdk = 35
    targetSdk = 35
}
buildFeatures { compose = true }
```
Add/confirm these dependencies (use the latest stable versions; the template supplies most Compose ones):
```kotlin
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("app.cash.turbine:turbine:1.1.0")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.03"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
```

- [ ] **Step 4: Declare permission and FileProvider in the manifest**

In `app/src/main/AndroidManifest.xml`, add the permission as a direct child of `<manifest>` (above `<application>`):
```xml
<uses-permission android:name="android.permission.READ_LOGS" />
```
Inside `<application>`, add:
```xml
<provider
    android:name="androidx.core.content.FileProvider"
    android:authorities="${applicationId}.fileprovider"
    android:exported="false"
    android:grantUriPermissions="true">
    <meta-data
        android:name="android.support.FILE_PROVIDER_PATHS"
        android:resource="@xml/file_paths" />
</provider>
```
Create `app/src/main/res/xml/file_paths.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <cache-path name="exports" path="exports/" />
</paths>
```

- [ ] **Step 5: Build to verify the scaffold**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "chore: scaffold Compose app (minSdk 35, READ_LOGS, FileProvider)"
```

---

### Task 2: Log model — `LogLevel` and `LogEntry`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/model/LogEntry.kt`
- Test: `app/src/test/java/dev/logcatreader/model/LogLevelTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces:
  - `enum class LogLevel(val code: Char)` with `VERBOSE('V'), DEBUG('D'), INFO('I'), WARN('W'), ERROR('E'), FATAL('F'), UNKNOWN('?')` and `companion object { fun fromCode(c: Char): LogLevel }`.
  - `data class LogEntry(timestamp: String, pid: Int, tid: Int, level: LogLevel, tag: String, message: String, raw: String)`.

- [ ] **Step 1: Write the failing test**

`app/src/test/java/dev/logcatreader/model/LogLevelTest.kt`:
```kotlin
package dev.logcatreader.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LogLevelTest {
    @Test fun fromCode_maps_known_levels() {
        assertEquals(LogLevel.ERROR, LogLevel.fromCode('E'))
        assertEquals(LogLevel.VERBOSE, LogLevel.fromCode('V'))
        assertEquals(LogLevel.FATAL, LogLevel.fromCode('F'))
    }
    @Test fun fromCode_unknown_falls_back() {
        assertEquals(LogLevel.UNKNOWN, LogLevel.fromCode('Z'))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.model.LogLevelTest"`
Expected: FAIL — `LogLevel` unresolved.

- [ ] **Step 3: Write minimal implementation**

`app/src/main/java/dev/logcatreader/model/LogEntry.kt`:
```kotlin
package dev.logcatreader.model

enum class LogLevel(val code: Char) {
    VERBOSE('V'), DEBUG('D'), INFO('I'), WARN('W'), ERROR('E'), FATAL('F'), UNKNOWN('?');

    companion object {
        fun fromCode(c: Char): LogLevel = entries.firstOrNull { it.code == c } ?: UNKNOWN
    }
}

data class LogEntry(
    val timestamp: String,
    val pid: Int,
    val tid: Int,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val raw: String,
)
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.model.LogLevelTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/logcatreader/model/LogEntry.kt app/src/test/java/dev/logcatreader/model/LogLevelTest.kt
git commit -m "feat: add LogEntry model and LogLevel enum"
```

---

### Task 3: `LogParser`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/data/LogParser.kt`
- Test: `app/src/test/java/dev/logcatreader/data/LogParserTest.kt`

**Interfaces:**
- Consumes: `LogEntry`, `LogLevel` (Task 2).
- Produces: `object LogParser { fun parse(line: String): LogEntry }`. Parses `threadtime` format; malformed lines return `LogEntry("", -1, -1, LogLevel.UNKNOWN, "", <line>, <line>)`.

- [ ] **Step 1: Write the failing test**

`app/src/test/java/dev/logcatreader/data/LogParserTest.kt`:
```kotlin
package dev.logcatreader.data

import dev.logcatreader.model.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class LogParserTest {
    @Test fun parses_threadtime_line() {
        val line = "09-08 12:34:56.789  1234  1256 I ActivityManager: Start proc for foo"
        val e = LogParser.parse(line)
        assertEquals("09-08 12:34:56.789", e.timestamp)
        assertEquals(1234, e.pid)
        assertEquals(1256, e.tid)
        assertEquals(LogLevel.INFO, e.level)
        assertEquals("ActivityManager", e.tag)
        assertEquals("Start proc for foo", e.message)
        assertEquals(line, e.raw)
    }

    @Test fun parses_message_containing_colons() {
        val line = "09-08 12:34:56.789  10  11 E MyTag: http://example.com failed: timeout"
        val e = LogParser.parse(line)
        assertEquals("MyTag", e.tag)
        assertEquals("http://example.com failed: timeout", e.message)
    }

    @Test fun malformed_line_is_kept_as_raw_unknown() {
        val line = "--------- beginning of main"
        val e = LogParser.parse(line)
        assertEquals(LogLevel.UNKNOWN, e.level)
        assertEquals(-1, e.pid)
        assertEquals(line, e.message)
        assertEquals(line, e.raw)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.data.LogParserTest"`
Expected: FAIL — `LogParser` unresolved.

- [ ] **Step 3: Write minimal implementation**

`app/src/main/java/dev/logcatreader/data/LogParser.kt`:
```kotlin
package dev.logcatreader.data

import dev.logcatreader.model.LogEntry
import dev.logcatreader.model.LogLevel

object LogParser {
    // MM-DD HH:MM:SS.mmm  PID  TID L TAG: message
    private val PATTERN = Regex(
        """^(\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+)\s+(\d+)\s+([A-Z])\s+(.*?):\s?(.*)$"""
    )

    fun parse(line: String): LogEntry {
        val match = PATTERN.matchEntire(line)
            ?: return LogEntry("", -1, -1, LogLevel.UNKNOWN, "", line, line)
        val (ts, pid, tid, lvl, tag, msg) = match.destructured
        return LogEntry(
            timestamp = ts,
            pid = pid.toInt(),
            tid = tid.toInt(),
            level = LogLevel.fromCode(lvl[0]),
            tag = tag.trim(),
            message = msg,
            raw = line,
        )
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.data.LogParserTest"`
Expected: PASS (all 3).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/logcatreader/data/LogParser.kt app/src/test/java/dev/logcatreader/data/LogParserTest.kt
git commit -m "feat: parse threadtime logcat lines into LogEntry"
```

---

### Task 4: `LogBuffer` (bounded ring buffer)

**Files:**
- Create: `app/src/main/java/dev/logcatreader/data/LogBuffer.kt`
- Test: `app/src/test/java/dev/logcatreader/data/LogBufferTest.kt`

**Interfaces:**
- Consumes: `LogEntry` (Task 2).
- Produces: `class LogBuffer(capacity: Int = 10_000)` with `fun add(entry: LogEntry)`, `fun snapshot(): List<LogEntry>`, `fun clear()`, `val size: Int`.

- [ ] **Step 1: Write the failing test**

`app/src/test/java/dev/logcatreader/data/LogBufferTest.kt`:
```kotlin
package dev.logcatreader.data

import dev.logcatreader.model.LogEntry
import dev.logcatreader.model.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class LogBufferTest {
    private fun entry(i: Int) =
        LogEntry("", i, i, LogLevel.INFO, "t", "m$i", "m$i")

    @Test fun evicts_oldest_beyond_capacity() {
        val buffer = LogBuffer(capacity = 3)
        (1..5).forEach { buffer.add(entry(it)) }
        val snap = buffer.snapshot()
        assertEquals(3, snap.size)
        assertEquals(listOf(3, 4, 5), snap.map { it.pid })
    }

    @Test fun clear_empties_buffer() {
        val buffer = LogBuffer(capacity = 3)
        buffer.add(entry(1))
        buffer.clear()
        assertEquals(0, buffer.size)
        assertEquals(emptyList<LogEntry>(), buffer.snapshot())
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.data.LogBufferTest"`
Expected: FAIL — `LogBuffer` unresolved.

- [ ] **Step 3: Write minimal implementation**

`app/src/main/java/dev/logcatreader/data/LogBuffer.kt`:
```kotlin
package dev.logcatreader.data

import dev.logcatreader.model.LogEntry

class LogBuffer(private val capacity: Int = 10_000) {
    private val deque = ArrayDeque<LogEntry>(capacity)

    @Synchronized
    fun add(entry: LogEntry) {
        if (deque.size >= capacity) deque.removeFirst()
        deque.addLast(entry)
    }

    @Synchronized
    fun snapshot(): List<LogEntry> = deque.toList()

    @Synchronized
    fun clear() = deque.clear()

    val size: Int
        @Synchronized get() = deque.size
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.data.LogBufferTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/logcatreader/data/LogBuffer.kt app/src/test/java/dev/logcatreader/data/LogBufferTest.kt
git commit -m "feat: add bounded ring-buffer LogBuffer"
```

---

### Task 5: `LogFilter`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/model/LogFilter.kt`
- Test: `app/src/test/java/dev/logcatreader/model/LogFilterTest.kt`

**Interfaces:**
- Consumes: `LogEntry`, `LogLevel` (Task 2).
- Produces: `data class LogFilter(minLevel: LogLevel = LogLevel.VERBOSE, selectedPids: Set<Int> = emptySet(), searchText: String = "")` with `fun matches(e: LogEntry): Boolean`. Level uses minimum-level semantics (V<D<I<W<E<F); `UNKNOWN` always passes the level gate. Search is case-insensitive substring over tag+message. Empty `selectedPids` means "all pids".

- [ ] **Step 1: Write the failing test**

`app/src/test/java/dev/logcatreader/model/LogFilterTest.kt`:
```kotlin
package dev.logcatreader.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogFilterTest {
    private fun entry(level: LogLevel, pid: Int = 1, tag: String = "T", msg: String = "hello") =
        LogEntry("", pid, pid, level, tag, msg, "$tag: $msg")

    @Test fun minLevel_excludes_below_and_includes_at_or_above() {
        val f = LogFilter(minLevel = LogLevel.WARN)
        assertFalse(f.matches(entry(LogLevel.INFO)))
        assertTrue(f.matches(entry(LogLevel.WARN)))
        assertTrue(f.matches(entry(LogLevel.ERROR)))
    }

    @Test fun unknown_always_passes_level_gate() {
        val f = LogFilter(minLevel = LogLevel.ERROR)
        assertTrue(f.matches(entry(LogLevel.UNKNOWN)))
    }

    @Test fun pid_filter_restricts_when_non_empty() {
        val f = LogFilter(selectedPids = setOf(42))
        assertFalse(f.matches(entry(LogLevel.INFO, pid = 1)))
        assertTrue(f.matches(entry(LogLevel.INFO, pid = 42)))
    }

    @Test fun search_matches_tag_or_message_case_insensitively() {
        val f = LogFilter(searchText = "TIMEOUT")
        assertTrue(f.matches(entry(LogLevel.INFO, msg = "socket timeout occurred")))
        assertTrue(f.matches(entry(LogLevel.INFO, tag = "TimeoutManager", msg = "x")))
        assertFalse(f.matches(entry(LogLevel.INFO, tag = "T", msg = "all good")))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.model.LogFilterTest"`
Expected: FAIL — `LogFilter` unresolved.

- [ ] **Step 3: Write minimal implementation**

`app/src/main/java/dev/logcatreader/model/LogFilter.kt`:
```kotlin
package dev.logcatreader.model

data class LogFilter(
    val minLevel: LogLevel = LogLevel.VERBOSE,
    val selectedPids: Set<Int> = emptySet(),
    val searchText: String = "",
) {
    fun matches(e: LogEntry): Boolean {
        if (rank(e.level) < rank(minLevel)) return false
        if (selectedPids.isNotEmpty() && e.pid !in selectedPids) return false
        if (searchText.isNotBlank() &&
            !e.tag.contains(searchText, ignoreCase = true) &&
            !e.message.contains(searchText, ignoreCase = true)
        ) return false
        return true
    }

    private companion object {
        val ORDER = listOf(
            LogLevel.VERBOSE, LogLevel.DEBUG, LogLevel.INFO,
            LogLevel.WARN, LogLevel.ERROR, LogLevel.FATAL,
        )
        fun rank(l: LogLevel): Int = ORDER.indexOf(l).let { if (it < 0) 0 else it }
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.model.LogFilterTest"`
Expected: PASS (all 4).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/logcatreader/model/LogFilter.kt app/src/test/java/dev/logcatreader/model/LogFilterTest.kt
git commit -m "feat: add LogFilter with level/pid/search matching"
```

---

### Task 6: `LogcatSource`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/data/LogcatSource.kt`

**Interfaces:**
- Consumes: nothing.
- Produces:
  - `interface LogcatSource { fun logLines(): Flow<String> }`
  - `class ProcessLogcatSource(io: CoroutineDispatcher = Dispatchers.IO) : LogcatSource` — spawns `logcat -v threadtime`, emits each stdout line, destroys the process on cancellation.

This task has no unit test (it shells out to a device binary). Correctness is exercised through `LogViewModel` (Task 10, with a fake source) and manual verification (Task 14). Keep the class trivially small so the interface is the tested seam.

- [ ] **Step 1: Write the implementation**

`app/src/main/java/dev/logcatreader/data/LogcatSource.kt`:
```kotlin
package dev.logcatreader.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

interface LogcatSource {
    fun logLines(): Flow<String>
}

class ProcessLogcatSource(
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : LogcatSource {
    override fun logLines(): Flow<String> = flow {
        val process = ProcessBuilder("logcat", "-v", "threadtime")
            .redirectErrorStream(true)
            .start()
        try {
            process.inputStream.bufferedReader().use { reader ->
                while (currentCoroutineContext().isActive) {
                    val line = reader.readLine() ?: break
                    emit(line)
                }
            }
        } finally {
            process.destroy()
        }
    }.flowOn(io)
}
```

- [ ] **Step 2: Compile to verify**

Run: `./gradlew compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/dev/logcatreader/data/LogcatSource.kt
git commit -m "feat: add LogcatSource spawning logcat threadtime stream"
```

---

### Task 7: `PermissionChecker`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/data/PermissionChecker.kt`

**Interfaces:**
- Consumes: `android.content.Context`.
- Produces:
  - `interface PermissionChecker { fun hasReadLogs(): Boolean }`
  - `class ContextPermissionChecker(context: Context) : PermissionChecker` — returns `context.checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED`.

Rationale: an ADB `pm grant` of `READ_LOGS` is reflected by `checkSelfPermission`, so this is reliable and synchronous — no need to probe by running `logcat`.

- [ ] **Step 1: Write the implementation**

`app/src/main/java/dev/logcatreader/data/PermissionChecker.kt`:
```kotlin
package dev.logcatreader.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

interface PermissionChecker {
    fun hasReadLogs(): Boolean
}

class ContextPermissionChecker(private val context: Context) : PermissionChecker {
    override fun hasReadLogs(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_LOGS) ==
            PackageManager.PERMISSION_GRANTED
}
```

- [ ] **Step 2: Compile to verify**

Run: `./gradlew compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/dev/logcatreader/data/PermissionChecker.kt
git commit -m "feat: add READ_LOGS PermissionChecker"
```

---

### Task 8: `PackageResolver` (PID → app)

**Files:**
- Create: `app/src/main/java/dev/logcatreader/data/PackageResolver.kt`

**Interfaces:**
- Consumes: `android.content.pm.PackageManager`.
- Produces:
  - `data class AppInfo(val pid: Int, val processName: String, val label: String?)`
  - `interface PackageResolver { suspend fun resolve(pid: Int): AppInfo? }`
  - `class ProcPackageResolver(pm: PackageManager, io: CoroutineDispatcher = Dispatchers.IO) : PackageResolver` — reads `/proc/<pid>/cmdline`, strips a `:suffix` process qualifier to get the base package, looks up the label via `PackageManager`, caches by pid. Returns `null` when `/proc` is unreadable.

Later tasks label the process picker from `AppInfo.label ?: AppInfo.processName ?: "pid <n>"`.

- [ ] **Step 1: Write the implementation**

`app/src/main/java/dev/logcatreader/data/PackageResolver.kt`:
```kotlin
package dev.logcatreader.data

import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class AppInfo(
    val pid: Int,
    val processName: String,
    val label: String?,
)

interface PackageResolver {
    suspend fun resolve(pid: Int): AppInfo?
}

class ProcPackageResolver(
    private val pm: PackageManager,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : PackageResolver {
    private val cache = ConcurrentHashMap<Int, AppInfo>()

    override suspend fun resolve(pid: Int): AppInfo? {
        cache[pid]?.let { return it }
        return withContext(io) {
            val processName = runCatching {
                File("/proc/$pid/cmdline").readText()
                    .trim { it <= ' ' || it == ' ' }
                    .substringBefore(' ')
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext null

            val basePackage = processName.substringBefore(':')
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(basePackage, 0)).toString()
            }.getOrNull()

            AppInfo(pid, processName, label).also { cache[pid] = it }
        }
    }
}
```

- [ ] **Step 2: Compile to verify**

Run: `./gradlew compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/dev/logcatreader/data/PackageResolver.kt
git commit -m "feat: resolve PID to app label via /proc + PackageManager"
```

---

### Task 9: `LogExporter`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/data/LogExporter.kt`

**Interfaces:**
- Consumes: `android.content.Context`, `LogEntry` (Task 2), `FileProvider`.
- Produces: `class LogExporter(context: Context)` with `fun export(entries: List<LogEntry>): Uri` — writes `entry.raw` lines to `cacheDir/exports/logcat_<millis>.txt` and returns a shareable `content://` URI via authority `"${context.packageName}.fileprovider"`.

- [ ] **Step 1: Write the implementation**

`app/src/main/java/dev/logcatreader/data/LogExporter.kt`:
```kotlin
package dev.logcatreader.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import dev.logcatreader.model.LogEntry
import java.io.File

class LogExporter(private val context: Context) {
    fun export(entries: List<LogEntry>): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "logcat_${System.currentTimeMillis()}.txt")
        file.writeText(entries.joinToString("\n") { it.raw })
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }
}
```

- [ ] **Step 2: Compile to verify**

Run: `./gradlew compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`. (`androidx.core:core-ktx` supplies `FileProvider`.)

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/dev/logcatreader/data/LogExporter.kt
git commit -m "feat: export filtered log to shareable txt via FileProvider"
```

---

### Task 10: `LogViewModel`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/ui/LogViewModel.kt`
- Test: `app/src/test/java/dev/logcatreader/ui/LogViewModelTest.kt`

**Interfaces:**
- Consumes: `LogcatSource` (Task 6), `PackageResolver`/`AppInfo` (Task 8), `LogParser` (Task 3), `LogBuffer` (Task 4), `LogFilter`/`LogEntry`/`LogLevel` (Tasks 2/5).
- Produces:
  - `data class UiState(entries: List<LogEntry>, filter: LogFilter, isPaused: Boolean, autoScroll: Boolean, processes: List<AppInfo>)`.
  - `class LogViewModel(source, resolver, buffer = LogBuffer()) : ViewModel()` with `val uiState: StateFlow<UiState>`, `fun start()`, `fun setFilter(f: LogFilter)`, `fun togglePause()`, `fun toggleAutoScroll()`, `fun clear()`.
  - Behavior: `start()` collects `source.logLines()`, parses each line, and while not paused appends to the buffer and republishes the snapshot; newly-seen pids are resolved and added to `processes`. `uiState.entries` is the buffer filtered by the active `LogFilter`.

- [ ] **Step 1: Write the failing test**

`app/src/test/java/dev/logcatreader/ui/LogViewModelTest.kt`:
```kotlin
package dev.logcatreader.ui

import app.cash.turbine.test
import dev.logcatreader.data.AppInfo
import dev.logcatreader.data.LogcatSource
import dev.logcatreader.data.PackageResolver
import dev.logcatreader.model.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LogViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(kotlinx.coroutines.test.StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val lines = listOf(
        "09-08 12:00:00.000  100  100 I TagA: alpha",
        "09-08 12:00:00.001  100  100 E TagA: beta error",
        "09-08 12:00:00.002  200  200 D TagB: gamma",
    )

    private val fakeSource = object : LogcatSource {
        override fun logLines(): Flow<String> = lines.asFlow()
    }
    private val fakeResolver = object : PackageResolver {
        override suspend fun resolve(pid: Int): AppInfo? =
            AppInfo(pid, "proc$pid", "App $pid")
    }

    @Test fun collects_and_exposes_all_entries_by_default() = runTest {
        val vm = LogViewModel(fakeSource, fakeResolver)
        vm.start()
        vm.uiState.test {
            var state = awaitItem()
            while (state.entries.size < 3) state = awaitItem()
            assertEquals(3, state.entries.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun error_level_filter_narrows_entries() = runTest {
        val vm = LogViewModel(fakeSource, fakeResolver)
        vm.start()
        vm.uiState.test {
            while (awaitItem().entries.size < 3) { /* drain until buffered */ }
            vm.setFilter(dev.logcatreader.model.LogFilter(minLevel = LogLevel.ERROR))
            var state = awaitItem()
            while (state.filter.minLevel != LogLevel.ERROR) state = awaitItem()
            assertEquals(1, state.entries.size)
            assertEquals(LogLevel.ERROR, state.entries.first().level)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun clear_empties_entries() = runTest {
        val vm = LogViewModel(fakeSource, fakeResolver)
        vm.start()
        vm.uiState.test {
            while (awaitItem().entries.size < 3) { /* drain */ }
            vm.clear()
            var state = awaitItem()
            while (state.entries.isNotEmpty()) state = awaitItem()
            assertTrue(state.entries.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.ui.LogViewModelTest"`
Expected: FAIL — `LogViewModel` unresolved.

- [ ] **Step 3: Write minimal implementation**

`app/src/main/java/dev/logcatreader/ui/LogViewModel.kt`:
```kotlin
package dev.logcatreader.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.logcatreader.data.AppInfo
import dev.logcatreader.data.LogBuffer
import dev.logcatreader.data.LogParser
import dev.logcatreader.data.LogcatSource
import dev.logcatreader.data.PackageResolver
import dev.logcatreader.model.LogEntry
import dev.logcatreader.model.LogFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val entries: List<LogEntry> = emptyList(),
    val filter: LogFilter = LogFilter(),
    val isPaused: Boolean = false,
    val autoScroll: Boolean = true,
    val processes: List<AppInfo> = emptyList(),
)

class LogViewModel(
    private val source: LogcatSource,
    private val resolver: PackageResolver,
    private val buffer: LogBuffer = LogBuffer(),
) : ViewModel() {

    private val entries = MutableStateFlow<List<LogEntry>>(emptyList())
    private val filter = MutableStateFlow(LogFilter())
    private val paused = MutableStateFlow(false)
    private val autoScroll = MutableStateFlow(true)
    private val processes = MutableStateFlow<List<AppInfo>>(emptyList())
    private val seenPids = mutableSetOf<Int>()

    val uiState: StateFlow<UiState> =
        combine(entries, filter, paused, autoScroll, processes) { list, f, p, auto, procs ->
            UiState(
                entries = list.filter(f::matches),
                filter = f,
                isPaused = p,
                autoScroll = auto,
                processes = procs,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun start() {
        viewModelScope.launch {
            source.logLines().map(LogParser::parse).collect { entry ->
                if (paused.value) return@collect
                buffer.add(entry)
                entries.value = buffer.snapshot()
                if (entry.pid > 0 && seenPids.add(entry.pid)) {
                    resolver.resolve(entry.pid)?.let { info ->
                        processes.update { current ->
                            (current + info).sortedBy { it.label ?: it.processName }
                        }
                    }
                }
            }
        }
    }

    fun setFilter(f: LogFilter) { filter.value = f }
    fun togglePause() { paused.update { !it } }
    fun toggleAutoScroll() { autoScroll.update { !it } }
    fun clear() {
        buffer.clear()
        entries.value = emptyList()
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.ui.LogViewModelTest"`
Expected: PASS (all 3).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/logcatreader/ui/LogViewModel.kt app/src/test/java/dev/logcatreader/ui/LogViewModelTest.kt
git commit -m "feat: add LogViewModel wiring source->parser->buffer->filter"
```

---

### Task 11: Level color mapping

**Files:**
- Create: `app/src/main/java/dev/logcatreader/ui/theme/LevelColor.kt`
- Test: `app/src/test/java/dev/logcatreader/ui/theme/LevelColorTest.kt`

**Interfaces:**
- Consumes: `LogLevel` (Task 2), Compose `Color`.
- Produces: `fun levelColor(level: LogLevel): Color` — a deterministic non-`@Composable` mapping (so it is JVM-unit-testable) returning a distinct color per level. FATAL/ERROR reds, WARN amber, INFO green, DEBUG blue, VERBOSE/UNKNOWN gray.

- [ ] **Step 1: Write the failing test**

`app/src/test/java/dev/logcatreader/ui/theme/LevelColorTest.kt`:
```kotlin
package dev.logcatreader.ui.theme

import dev.logcatreader.model.LogLevel
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelColorTest {
    @Test fun distinct_colors_for_error_and_info() {
        assertNotEquals(levelColor(LogLevel.ERROR), levelColor(LogLevel.INFO))
    }
    @Test fun error_and_fatal_are_both_reddish_but_defined() {
        // Just assert stability: same input -> same output.
        assertEquals(levelColor(LogLevel.FATAL), levelColor(LogLevel.FATAL))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.ui.theme.LevelColorTest"`
Expected: FAIL — `levelColor` unresolved.

- [ ] **Step 3: Write minimal implementation**

`app/src/main/java/dev/logcatreader/ui/theme/LevelColor.kt`:
```kotlin
package dev.logcatreader.ui.theme

import androidx.compose.ui.graphics.Color
import dev.logcatreader.model.LogLevel

fun levelColor(level: LogLevel): Color = when (level) {
    LogLevel.FATAL -> Color(0xFFB00020)
    LogLevel.ERROR -> Color(0xFFD32F2F)
    LogLevel.WARN -> Color(0xFFF9A825)
    LogLevel.INFO -> Color(0xFF388E3C)
    LogLevel.DEBUG -> Color(0xFF1976D2)
    LogLevel.VERBOSE -> Color(0xFF757575)
    LogLevel.UNKNOWN -> Color(0xFF9E9E9E)
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew testDebugUnitTest --tests "dev.logcatreader.ui.theme.LevelColorTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/dev/logcatreader/ui/theme/LevelColor.kt app/src/test/java/dev/logcatreader/ui/theme/LevelColorTest.kt
git commit -m "feat: add per-level severity color mapping"
```

---

### Task 12: `SetupScreen`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/ui/SetupScreen.kt`

**Interfaces:**
- Consumes: package name (String), `onRecheck: () -> Unit` callback, Compose Material 3, clipboard.
- Produces: `@Composable fun SetupScreen(packageName: String, onRecheck: () -> Unit)` — shows the exact `adb shell pm grant <pkg> android.permission.READ_LOGS` command, a copy-to-clipboard button, numbered instructions, and a "Re-check" button.

- [ ] **Step 1: Write the implementation**

`app/src/main/java/dev/logcatreader/ui/SetupScreen.kt`:
```kotlin
package dev.logcatreader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
fun SetupScreen(packageName: String, onRecheck: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val command = "adb shell pm grant $packageName android.permission.READ_LOGS"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Grant log access", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Reading the full device logcat requires the READ_LOGS permission, " +
                "which must be granted once over ADB. Connect this device to a computer " +
                "with USB debugging enabled and run:",
            style = MaterialTheme.typography.bodyMedium,
        )
        Card {
            Text(
                text = command,
                modifier = Modifier.padding(16.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(command)) }) {
            Text("Copy command")
        }
        Text(
            "The grant persists across reboots until the app is uninstalled. " +
                "After running it, tap Re-check.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(onClick = onRecheck) { Text("Re-check permission") }
    }
}
```

- [ ] **Step 2: Compile to verify**

Run: `./gradlew compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/dev/logcatreader/ui/SetupScreen.kt
git commit -m "feat: add SetupScreen with ADB grant instructions"
```

---

### Task 13: `FilterBar` and `LogList`

**Files:**
- Create: `app/src/main/java/dev/logcatreader/ui/FilterBar.kt`
- Create: `app/src/main/java/dev/logcatreader/ui/LogList.kt`

**Interfaces:**
- Consumes: `LogFilter`, `LogLevel`, `LogEntry` (Tasks 2/5), `AppInfo` (Task 8), `levelColor` (Task 11).
- Produces:
  - `@Composable fun FilterBar(filter: LogFilter, processes: List<AppInfo>, onFilterChange: (LogFilter) -> Unit)` — a level dropdown, a process dropdown (pids; empty selection = All), and a search `TextField`.
  - `@Composable fun LogList(entries: List<LogEntry>, autoScroll: Boolean)` — a `LazyColumn` of monospace rows tinted by `levelColor`, auto-scrolling to the tail when `autoScroll` is true.

- [ ] **Step 1: Write `FilterBar`**

`app/src/main/java/dev/logcatreader/ui/FilterBar.kt`:
```kotlin
package dev.logcatreader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.logcatreader.data.AppInfo
import dev.logcatreader.model.LogFilter
import dev.logcatreader.model.LogLevel

@Composable
fun FilterBar(
    filter: LogFilter,
    processes: List<AppInfo>,
    onFilterChange: (LogFilter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LevelSelector(filter.minLevel) { onFilterChange(filter.copy(minLevel = it)) }
        ProcessSelector(processes, filter.selectedPids) {
            onFilterChange(filter.copy(selectedPids = it))
        }
    }
    OutlinedTextField(
        value = filter.searchText,
        onValueChange = { onFilterChange(filter.copy(searchText = it)) },
        label = { Text("Search") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
}

@Composable
private fun LevelSelector(current: LogLevel, onPick: (LogLevel) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("Level: ${current.name}") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(
                LogLevel.VERBOSE, LogLevel.DEBUG, LogLevel.INFO,
                LogLevel.WARN, LogLevel.ERROR, LogLevel.FATAL,
            ).forEach { level ->
                DropdownMenuItem(
                    text = { Text(level.name) },
                    onClick = { onPick(level); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun ProcessSelector(
    processes: List<AppInfo>,
    selected: Set<Int>,
    onPick: (Set<Int>) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = when {
        selected.isEmpty() -> "App: All"
        else -> "App: ${selected.size} selected"
    }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("All apps") }, onClick = {
                onPick(emptySet()); expanded = false
            })
            processes.forEach { info ->
                val name = info.label ?: info.processName
                DropdownMenuItem(
                    text = { Text("$name (${info.pid})") },
                    onClick = { onPick(setOf(info.pid)); expanded = false },
                )
            }
        }
    }
}
```

- [ ] **Step 2: Write `LogList`**

`app/src/main/java/dev/logcatreader/ui/LogList.kt`:
```kotlin
package dev.logcatreader.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.logcatreader.model.LogEntry
import dev.logcatreader.ui.theme.levelColor

@Composable
fun LogList(entries: List<LogEntry>, autoScroll: Boolean) {
    val listState = rememberLazyListState()

    LaunchedEffect(entries.size, autoScroll) {
        if (autoScroll && entries.isNotEmpty()) {
            listState.scrollToItem(entries.lastIndex)
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
        items(entries, key = { it.raw.hashCode() to it.pid }) { entry ->
            Text(
                text = "${entry.level.code}  ${entry.tag}: ${entry.message}",
                color = levelColor(entry.level),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}
```

- [ ] **Step 3: Compile to verify**

Run: `./gradlew compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/dev/logcatreader/ui/FilterBar.kt app/src/main/java/dev/logcatreader/ui/LogList.kt
git commit -m "feat: add FilterBar and color-coded LogList composables"
```

---

### Task 14: `LogScreen`, `MainActivity` wiring, and manual verification

**Files:**
- Create: `app/src/main/java/dev/logcatreader/ui/LogScreen.kt`
- Modify: `app/src/main/java/dev/logcatreader/MainActivity.kt` (replace template body)
- Test: `app/src/androidTest/java/dev/logcatreader/SetupRoutingTest.kt`

**Interfaces:**
- Consumes: everything from Tasks 6–13.
- Produces:
  - `@Composable fun LogScreen(viewModel: LogViewModel, onExport: (List<LogEntry>) -> Unit)` — a `Scaffold` with a `TopAppBar` holding actions: pause/resume, autoscroll toggle, clear, export; body = `FilterBar` + `LogList` bound to `uiState`.
  - `MainActivity` that checks permission on create/resume: if not granted → `SetupScreen`; else builds the ViewModel (with `ProcessLogcatSource` + `ProcPackageResolver`), calls `start()`, and shows `LogScreen`. Export builds a share `Intent` via `LogExporter`.

- [ ] **Step 1: Write `LogScreen`**

`app/src/main/java/dev/logcatreader/ui/LogScreen.kt`:
```kotlin
package dev.logcatreader.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.logcatreader.model.LogEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(viewModel: LogViewModel, onExport: (List<LogEntry>) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Logcat Reader") },
                actions = {
                    IconButton(onClick = { viewModel.togglePause() }) {
                        Icon(
                            if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (state.isPaused) "Resume" else "Pause",
                        )
                    }
                    IconButton(onClick = { viewModel.toggleAutoScroll() }) {
                        Icon(Icons.Filled.VerticalAlignBottom, contentDescription = "Autoscroll")
                    }
                    IconButton(onClick = { viewModel.clear() }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Clear")
                    }
                    IconButton(onClick = { onExport(state.entries) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Export")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FilterBar(
                filter = state.filter,
                processes = state.processes,
                onFilterChange = viewModel::setFilter,
            )
            LogList(entries = state.entries, autoScroll = state.autoScroll)
        }
    }
}
```
Add `implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")` to `app/build.gradle.kts` for `collectAsStateWithLifecycle`.

- [ ] **Step 2: Rewrite `MainActivity`**

`app/src/main/java/dev/logcatreader/MainActivity.kt`:
```kotlin
package dev.logcatreader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.logcatreader.data.ContextPermissionChecker
import dev.logcatreader.data.LogExporter
import dev.logcatreader.data.ProcPackageResolver
import dev.logcatreader.data.ProcessLogcatSource
import dev.logcatreader.model.LogEntry
import dev.logcatreader.ui.LogScreen
import dev.logcatreader.ui.LogViewModel
import dev.logcatreader.ui.SetupScreen
import dev.logcatreader.ui.theme.LogcatReaderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val checker = ContextPermissionChecker(applicationContext)
        val exporter = LogExporter(applicationContext)

        setContent {
            LogcatReaderTheme {
                var granted by remember { mutableStateOf(checker.hasReadLogs()) }
                if (!granted) {
                    SetupScreen(
                        packageName = packageName,
                        onRecheck = { granted = checker.hasReadLogs() },
                    )
                } else {
                    val viewModel = remember {
                        LogViewModel(
                            source = ProcessLogcatSource(),
                            resolver = ProcPackageResolver(applicationContext.packageManager),
                        ).also { it.start() }
                    }
                    LogScreen(viewModel = viewModel, onExport = shareLog(exporter))
                }
            }
        }
    }

    private fun shareLog(exporter: LogExporter): (List<LogEntry>) -> Unit = { entries ->
        if (entries.isNotEmpty()) {
            val uri = exporter.export(entries)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share log"))
        }
    }
}
```
Note: `LogcatReaderTheme` is the template's generated theme (its name follows the app name; adjust the import if the template named it differently).

- [ ] **Step 3: Write the instrumented routing test**

`app/src/androidTest/java/dev/logcatreader/SetupRoutingTest.kt`:
```kotlin
package dev.logcatreader

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.logcatreader.ui.SetupScreen
import org.junit.Rule
import org.junit.Test

class SetupRoutingTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun setup_screen_shows_grant_command() {
        composeRule.setContent {
            SetupScreen(packageName = "dev.logcatreader", onRecheck = {})
        }
        composeRule.onNodeWithText("Grant log access").assertIsDisplayed()
        composeRule.onNodeWithText("Copy command").assertIsDisplayed()
    }
}
```

- [ ] **Step 4: Build, install, and manually verify on a device/emulator**

Run:
```bash
./gradlew assembleDebug
android emulator list      # or connect an Android 15 device
android run --apks app/build/outputs/apk/debug/app-debug.apk
# Grant the permission once:
adb shell pm grant dev.logcatreader android.permission.READ_LOGS
```
Expected: before the grant the app shows **SetupScreen**; after the grant + tapping **Re-check**, the live log list streams. Verify: level dropdown narrows lines, the app picker filters by pid, search filters, pause freezes the stream, clear empties it, and Share produces a `.txt`.

- [ ] **Step 5: Run the instrumented test**

Run: `./gradlew connectedDebugAndroidTest --tests "dev.logcatreader.SetupRoutingTest"`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat: wire LogScreen + MainActivity with Setup routing and share export"
```

---

### Task 15: README and Play Store copy

**Files:**
- Create: `README.md`
- Create: `docs/play-store-listing.md`

**Interfaces:**
- Consumes: nothing.
- Produces: user-facing documentation that states the ADB-grant requirement plainly (a Global Constraint / spec requirement).

- [ ] **Step 1: Write `README.md`**

`README.md`:
```markdown
# Logcat Reader

A native Android 15 app (Kotlin + Jetpack Compose + Material 3) that live-streams the
device logcat with filtering by app/process and log level, free-text search,
pause/resume/clear, color-coded severity, and export/share.

## Requirement: one-time ADB permission grant

Reading the full device logcat requires the `READ_LOGS` permission, which Android only
grants to system apps or via ADB. After installing, grant it once from a computer with
USB debugging enabled:

    adb shell pm grant dev.logcatreader android.permission.READ_LOGS

The grant persists across reboots until the app is uninstalled. Until it is granted, the
app shows setup instructions instead of the log view.

## Build

    ./gradlew assembleDebug

## Test

    ./gradlew testDebugUnitTest            # JVM unit tests
    ./gradlew connectedDebugAndroidTest    # instrumented tests (device/emulator)
```

- [ ] **Step 2: Write the Play Store listing note**

`docs/play-store-listing.md`:
```markdown
# Play Store Listing Notes

**Short description:** Live logcat viewer with app/process and level filters, search, and export.

**Full description — MUST include this paragraph:**

> Logcat Reader requires the READ_LOGS permission to display system-wide logs. Because
> Android restricts this permission, you must grant it once via ADB:
> `adb shell pm grant dev.logcatreader android.permission.READ_LOGS`
> The app cannot read other apps' logs until this one-time step is completed.

**minSdk:** Android 15 (API 35).
```

- [ ] **Step 3: Commit**

```bash
git add README.md docs/play-store-listing.md
git commit -m "docs: add README and Play Store listing with ADB-grant requirement"
```

---

## Self-Review

**Spec coverage:**
- Live stream → Tasks 6, 10, 13, 14. ✓
- Filter by app/process → Tasks 5, 8, 10, 13. ✓
- Filter by level → Tasks 5, 13. ✓
- Free-text search → Tasks 5, 13. ✓
- Pause/resume + clear + autoscroll → Tasks 10, 13, 14. ✓
- Export/share → Tasks 9, 14. ✓
- Color-coded levels → Tasks 11, 13. ✓
- ADB-grant access model + SetupScreen → Tasks 7, 12, 14, 15. ✓
- minSdk 35 / Kotlin / Compose / Material 3 → Task 1 + Global Constraints. ✓
- 10k ring buffer → Task 4. ✓
- Hybrid in-app filtering → Task 10. ✓
- `threadtime` parsing incl. malformed lines → Task 3. ✓
- Testing strategy (unit + light instrumented) → Tasks 2–5, 10, 11 (unit); 14 (instrumented). ✓

**Type consistency:** `LogEntry`, `LogLevel`, `LogFilter`, `LogBuffer`, `LogcatSource`, `PackageResolver`/`AppInfo`, `PermissionChecker`, `LogExporter`, `LogViewModel`/`UiState`, `levelColor` — names and signatures are used consistently across producing and consuming tasks.

**Placeholder scan:** No TBD/TODO/"handle edge cases" placeholders; every code step contains complete code. The one known adjust-on-contact detail (the template's generated theme name `LogcatReaderTheme`) is called out explicitly in Task 14.
```
