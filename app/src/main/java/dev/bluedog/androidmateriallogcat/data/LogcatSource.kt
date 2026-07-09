// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface LogcatSource {
    fun logLines(): Flow<String>
}

class ProcessLogcatSource(
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : LogcatSource {
    override fun logLines(): Flow<String> = channelFlow {
        val process = ProcessBuilder("logcat", "-v", "threadtime")
            .redirectErrorStream(true)
            .start()
        // Read on a child coroutine so the awaitClose cleanup (which runs on this
        // producer coroutine) can destroy the process and unblock a stuck readLine()
        // the instant the collector cancels — rather than waiting for the next line.
        val reader = process.inputStream.bufferedReader()
        launch {
            try {
                while (isActive) {
                    val line = reader.readLine() ?: break
                    trySend(line)
                }
            } finally {
                close()
            }
        }
        awaitClose {
            process.destroy()
            runCatching { reader.close() }
        }
    }.flowOn(io)
}
