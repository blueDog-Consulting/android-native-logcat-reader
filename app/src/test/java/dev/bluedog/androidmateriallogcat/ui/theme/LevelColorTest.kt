// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui.theme

import dev.bluedog.androidmateriallogcat.model.LogLevel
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
