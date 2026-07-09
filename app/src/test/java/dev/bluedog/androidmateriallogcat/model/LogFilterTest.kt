// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.model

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
