// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bluedog.androidmateriallogcat.data.AppInfo
import dev.bluedog.androidmateriallogcat.model.LogFilter
import dev.bluedog.androidmateriallogcat.model.LogLevel

@Composable
fun FilterBar(
    filter: LogFilter,
    processes: List<AppInfo>,
    onFilterChange: (LogFilter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LevelSelector(filter.minLevel) { onFilterChange(filter.copy(minLevel = it)) }
        ProcessSelector(processes, filter.selectedPids) {
            onFilterChange(filter.copy(selectedPids = it))
        }
    }
    OutlinedTextField(
        value = filter.searchText,
        onValueChange = { onFilterChange(filter.copy(searchText = it)) },
        label = { Text("Search") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
}

@Composable
private fun LevelSelector(current: LogLevel, onPick: (LogLevel) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("Level: ${current.name}") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(
                LogLevel.VERBOSE, LogLevel.DEBUG, LogLevel.INFO,
                LogLevel.WARN, LogLevel.ERROR, LogLevel.FATAL,
            ).forEach { level ->
                DropdownMenuItem(
                    text = { Text(level.name) },
                    onClick = { onPick(level); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun ProcessSelector(
    processes: List<AppInfo>,
    selected: Set<Int>,
    onPick: (Set<Int>) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = when {
        selected.isEmpty() -> "App: All"
        else -> "App: ${selected.size} selected"
    }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("All apps") }, onClick = {
                onPick(emptySet()); expanded = false
            })
            processes.forEach { info ->
                val name = info.label ?: info.processName
                DropdownMenuItem(
                    text = { Text("$name (${info.pid})") },
                    onClick = { onPick(setOf(info.pid)); expanded = false },
                )
            }
        }
    }
}
