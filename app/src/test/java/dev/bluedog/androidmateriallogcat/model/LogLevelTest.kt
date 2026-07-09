// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.model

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
