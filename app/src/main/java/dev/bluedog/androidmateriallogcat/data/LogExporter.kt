// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import dev.bluedog.androidmateriallogcat.model.LogEntry
import java.io.File

class LogExporter(private val context: Context) {
    fun export(entries: List<LogEntry>): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Keep only the latest export; prune any files left from previous shares.
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "logcat_${System.currentTimeMillis()}.txt")
        file.writeText(entries.joinToString("\n") { it.raw })
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }
}
