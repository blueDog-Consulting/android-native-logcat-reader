// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

interface LogcatSource {
    fun logLines(): Flow<String>
}

class ProcessLogcatSource(
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : LogcatSource {
    override fun logLines(): Flow<String> = flow {
        val process = ProcessBuilder("logcat", "-v", "threadtime")
            .redirectErrorStream(true)
            .start()
        try {
            process.inputStream.bufferedReader().use { reader ->
                while (currentCoroutineContext().isActive) {
                    val line = reader.readLine() ?: break
                    emit(line)
                }
            }
        } finally {
            process.destroy()
        }
    }.flowOn(io)
}
