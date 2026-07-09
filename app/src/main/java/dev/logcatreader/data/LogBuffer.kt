// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.logcatreader.data

import dev.logcatreader.model.LogEntry

class LogBuffer(private val capacity: Int = 10_000) {
    private val deque = ArrayDeque<LogEntry>(capacity)

    @Synchronized
    fun add(entry: LogEntry) {
        if (deque.size >= capacity) deque.removeFirst()
        deque.addLast(entry)
    }

    @Synchronized
    fun snapshot(): List<LogEntry> = deque.toList()

    @Synchronized
    fun clear() = deque.clear()

    val size: Int
        @Synchronized get() = deque.size
}
