// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import dev.bluedog.androidmateriallogcat.model.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class LogParserTest {
    @Test fun parses_threadtime_line() {
        val line = "09-08 12:34:56.789  1234  1256 I ActivityManager: Start proc for foo"
        val e = LogParser.parse(line)
        assertEquals("09-08 12:34:56.789", e.timestamp)
        assertEquals(1234, e.pid)
        assertEquals(1256, e.tid)
        assertEquals(LogLevel.INFO, e.level)
        assertEquals("ActivityManager", e.tag)
        assertEquals("Start proc for foo", e.message)
        assertEquals(line, e.raw)
    }

    @Test fun parses_message_containing_colons() {
        val line = "09-08 12:34:56.789  10  11 E MyTag: http://example.com failed: timeout"
        val e = LogParser.parse(line)
        assertEquals("MyTag", e.tag)
        assertEquals("http://example.com failed: timeout", e.message)
    }

    @Test fun malformed_line_is_kept_as_raw_unknown() {
        val line = "--------- beginning of main"
        val e = LogParser.parse(line)
        assertEquals(LogLevel.UNKNOWN, e.level)
        assertEquals(-1, e.pid)
        assertEquals(line, e.message)
        assertEquals(line, e.raw)
    }
}
