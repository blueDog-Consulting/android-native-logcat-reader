// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.model

data class LogFilter(
    val minLevel: LogLevel = LogLevel.VERBOSE,
    val selectedPids: Set<Int> = emptySet(),
    val searchText: String = "",
) {
    fun matches(e: LogEntry): Boolean {
        // LogLevel is declared in ascending severity order, so ordinal is the severity rank.
        // UNKNOWN is always shown regardless of minLevel.
        if (e.level != LogLevel.UNKNOWN && e.level.ordinal < minLevel.ordinal) return false
        if (selectedPids.isNotEmpty() && e.pid !in selectedPids) return false
        if (searchText.isNotBlank() &&
            !e.tag.contains(searchText, ignoreCase = true) &&
            !e.message.contains(searchText, ignoreCase = true)
        ) return false
        return true
    }
}
