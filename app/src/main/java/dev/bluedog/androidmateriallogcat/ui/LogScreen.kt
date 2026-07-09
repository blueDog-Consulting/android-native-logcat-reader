// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bluedog.androidmateriallogcat.model.LogEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(viewModel: LogViewModel, onExport: (List<LogEntry>) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Logcat Reader") },
                actions = {
                    IconButton(onClick = { viewModel.togglePause() }) {
                        Icon(
                            if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (state.isPaused) "Resume" else "Pause",
                        )
                    }
                    IconButton(onClick = { viewModel.toggleAutoScroll() }) {
                        Icon(Icons.Filled.VerticalAlignBottom, contentDescription = "Autoscroll")
                    }
                    IconButton(onClick = { viewModel.clear() }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Clear")
                    }
                    IconButton(onClick = { onExport(state.entries) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Export")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            FilterBar(
                filter = state.filter,
                processes = state.processes,
                onFilterChange = viewModel::setFilter,
            )
            if (state.entries.isEmpty()) {
                EmptyMessage(
                    hasAnyLogs = state.totalCount > 0,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                LogList(entries = state.entries, autoScroll = state.autoScroll)
            }
        }
    }
}

@Composable
private fun EmptyMessage(hasAnyLogs: Boolean, modifier: Modifier = Modifier) {
    val message = if (hasAnyLogs) {
        "No log lines match the current filter."
    } else {
        "Waiting for logs…\n\nIf the list stays empty, make sure you tapped \"Allow\" on the " +
            "system \"access all device logs\" prompt (Android 15+)."
    }
    Box(modifier = modifier.padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
