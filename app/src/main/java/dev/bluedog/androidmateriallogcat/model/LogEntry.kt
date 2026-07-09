// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.model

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
