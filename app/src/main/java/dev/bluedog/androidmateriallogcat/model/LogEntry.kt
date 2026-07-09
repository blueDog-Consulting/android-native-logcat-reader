// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.model

/**
 * Log severity levels, declared in ascending severity order so [ordinal] is the severity
 * rank (VERBOSE lowest, FATAL highest). UNKNOWN is last and is treated as always-visible by
 * [LogFilter], never as a selectable minimum level.
 */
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
