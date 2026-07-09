// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.logcatreader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.logcatreader.data.ContextPermissionChecker
import dev.logcatreader.data.LogExporter
import dev.logcatreader.data.ProcPackageResolver
import dev.logcatreader.data.ProcessLogcatSource
import dev.logcatreader.model.LogEntry
import dev.logcatreader.ui.LogScreen
import dev.logcatreader.ui.LogViewModel
import dev.logcatreader.ui.SetupScreen
import dev.logcatreader.theme.LogcatReaderTheme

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
                    val viewModel = remember {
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
