// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.FlowPreview
import dev.bluedog.androidmateriallogcat.data.AppInfo
import dev.bluedog.androidmateriallogcat.data.LogBuffer
import dev.bluedog.androidmateriallogcat.data.LogParser
import dev.bluedog.androidmateriallogcat.data.LogcatSource
import dev.bluedog.androidmateriallogcat.data.PackageResolver
import dev.bluedog.androidmateriallogcat.model.LogEntry
import dev.bluedog.androidmateriallogcat.model.LogFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val entries: List<LogEntry> = emptyList(),
    val filter: LogFilter = LogFilter(),
    val isPaused: Boolean = false,
    val autoScroll: Boolean = true,
    val processes: List<AppInfo> = emptyList(),
    val totalCount: Int = 0,
)

class LogViewModel(
    private val source: LogcatSource,
    private val resolver: PackageResolver,
    private val buffer: LogBuffer = LogBuffer(),
    private val publishIntervalMs: Long = 100L,
) : ViewModel() {

    private val filter = MutableStateFlow(LogFilter())
    private val paused = MutableStateFlow(false)
    private val autoScroll = MutableStateFlow(true)
    private val processes = MutableStateFlow<List<AppInfo>>(emptyList())
    private val bufferTick = MutableStateFlow(0)
    private val seenPids = mutableSetOf<Int>()
    private var started = false

    // Snapshot the buffer at UI cadence instead of per line: the O(n) copy + downstream
    // re-filter run at most once per publishIntervalMs under a busy stream. Sampling lives
    // inside the uiState flow so it starts/stops with subscription (no orphaned collector).
    @OptIn(FlowPreview::class)
    private val throttledEntries: Flow<List<LogEntry>> =
        bufferTick.sample(publishIntervalMs)
            .map { buffer.snapshot() }
            .onStart { emit(buffer.snapshot()) }

    val uiState: StateFlow<UiState> =
        combine(throttledEntries, filter, paused, autoScroll, processes) { list, f, p, auto, procs ->
            UiState(
                entries = list.filter(f::matches),
                filter = f,
                isPaused = p,
                autoScroll = auto,
                processes = procs,
                totalCount = list.size,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun start() {
        if (started) return
        started = true
        // Ingest: O(1) per line — buffer the entry, note new PIDs, signal a change.
        viewModelScope.launch {
            source.logLines().map(LogParser::parse).collect { entry ->
                if (paused.value) return@collect
                buffer.add(entry)
                bufferTick.update { it + 1 }
                if (entry.pid > 0 && seenPids.add(entry.pid)) {
                    resolver.resolve(entry.pid)?.let { info ->
                        processes.update { current ->
                            (current + info).sortedBy { it.label ?: it.processName }
                        }
                    }
                }
            }
        }
    }

    fun setFilter(f: LogFilter) { filter.value = f }
    fun togglePause() { paused.update { !it } }
    fun toggleAutoScroll() { autoScroll.update { !it } }
    fun clear() {
        buffer.clear()
        bufferTick.update { it + 1 } // republish the now-empty buffer on the next tick
    }
}
