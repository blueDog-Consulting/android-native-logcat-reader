// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui.theme

import androidx.compose.ui.graphics.Color
import dev.bluedog.androidmateriallogcat.model.LogLevel

fun levelColor(level: LogLevel): Color = when (level) {
    LogLevel.FATAL -> Color(0xFFB00020)
    LogLevel.ERROR -> Color(0xFFD32F2F)
    LogLevel.WARN -> Color(0xFFF9A825)
    LogLevel.INFO -> Color(0xFF388E3C)
    LogLevel.DEBUG -> Color(0xFF1976D2)
    LogLevel.VERBOSE -> Color(0xFF757575)
    LogLevel.UNKNOWN -> Color(0xFF9E9E9E)
}
