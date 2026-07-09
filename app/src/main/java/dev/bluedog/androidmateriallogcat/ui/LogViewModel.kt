// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bluedog.androidmateriallogcat.data.AppInfo
import dev.bluedog.androidmateriallogcat.data.LogBuffer
import dev.bluedog.androidmateriallogcat.data.LogParser
import dev.bluedog.androidmateriallogcat.data.LogcatSource
import dev.bluedog.androidmateriallogcat.data.PackageResolver
import dev.bluedog.androidmateriallogcat.model.LogEntry
import dev.bluedog.androidmateriallogcat.model.LogFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val entries: List<LogEntry> = emptyList(),
    val filter: LogFilter = LogFilter(),
    val isPaused: Boolean = false,
    val autoScroll: Boolean = true,
    val processes: List<AppInfo> = emptyList(),
)

class LogViewModel(
    private val source: LogcatSource,
    private val resolver: PackageResolver,
    private val buffer: LogBuffer = LogBuffer(),
) : ViewModel() {

    private val entries = MutableStateFlow<List<LogEntry>>(emptyList())
    private val filter = MutableStateFlow(LogFilter())
    private val paused = MutableStateFlow(false)
    private val autoScroll = MutableStateFlow(true)
    private val processes = MutableStateFlow<List<AppInfo>>(emptyList())
    private val seenPids = mutableSetOf<Int>()
    private var started = false

    val uiState: StateFlow<UiState> =
        combine(entries, filter, paused, autoScroll, processes) { list, f, p, auto, procs ->
            UiState(
                entries = list.filter(f::matches),
                filter = f,
                isPaused = p,
                autoScroll = auto,
                processes = procs,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            source.logLines().map(LogParser::parse).collect { entry ->
                if (paused.value) return@collect
                buffer.add(entry)
                entries.value = buffer.snapshot()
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
        entries.value = emptyList()
    }
}
