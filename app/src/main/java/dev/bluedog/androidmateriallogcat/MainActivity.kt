// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bluedog.androidmateriallogcat.data.ContextPermissionChecker
import dev.bluedog.androidmateriallogcat.data.LogExporter
import dev.bluedog.androidmateriallogcat.data.ProcPackageResolver
import dev.bluedog.androidmateriallogcat.data.ProcessLogcatSource
import dev.bluedog.androidmateriallogcat.model.LogEntry
import dev.bluedog.androidmateriallogcat.ui.LogScreen
import dev.bluedog.androidmateriallogcat.ui.LogViewModel
import dev.bluedog.androidmateriallogcat.ui.SetupScreen
import dev.bluedog.androidmateriallogcat.theme.LogcatReaderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val checker = ContextPermissionChecker(applicationContext)
        val exporter = LogExporter(applicationContext)

        setContent {
            LogcatReaderTheme {
                var granted by remember { mutableStateOf(checker.hasReadLogs()) }
                if (!granted) {
                    SetupScreen(
                        packageName = packageName,
                        onRecheck = { granted = checker.hasReadLogs() },
                    )
                } else {
                    // viewModel {} scopes the instance to the Activity's ViewModelStore, so it
                    // survives configuration changes and is cleared (cancelling viewModelScope,
                    // which stops the logcat process) exactly once when the Activity finishes.
                    val viewModel = viewModel {
                        LogViewModel(
                            source = ProcessLogcatSource(),
                            resolver = ProcPackageResolver(applicationContext.packageManager),
                        ).also { it.start() }
                    }
                    LogScreen(viewModel = viewModel, onExport = shareLog(exporter))
                }
            }
        }
    }

    private fun shareLog(exporter: LogExporter): (List<LogEntry>) -> Unit = { entries ->
        if (entries.isNotEmpty()) {
            val uri = exporter.export(entries)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share log"))
        }
    }
}
