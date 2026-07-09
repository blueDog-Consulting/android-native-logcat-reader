// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import dev.bluedog.androidmateriallogcat.model.LogEntry
import dev.bluedog.androidmateriallogcat.model.LogLevel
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
