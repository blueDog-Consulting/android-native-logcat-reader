// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import dev.bluedog.androidmateriallogcat.model.LogEntry
import dev.bluedog.androidmateriallogcat.model.LogLevel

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
