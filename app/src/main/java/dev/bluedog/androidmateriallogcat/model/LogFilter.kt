// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.model

data class LogFilter(
    val minLevel: LogLevel = LogLevel.VERBOSE,
    val selectedPids: Set<Int> = emptySet(),
    val searchText: String = "",
) {
    fun matches(e: LogEntry): Boolean {
        if (e.level != LogLevel.UNKNOWN && rank(e.level) < rank(minLevel)) return false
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
