// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class AppInfo(
    val pid: Int,
    val processName: String,
    val label: String?,
)

interface PackageResolver {
    suspend fun resolve(pid: Int): AppInfo?
}

class ProcPackageResolver(
    private val pm: PackageManager,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : PackageResolver {
    private val cache = ConcurrentHashMap<Int, AppInfo>()

    override suspend fun resolve(pid: Int): AppInfo? {
        cache[pid]?.let { return it }
        return withContext(io) {
            val processName = runCatching {
                File("/proc/$pid/cmdline").readText()
                    .trim { it <= ' ' || it == '\u0000' }
                    .substringBefore('\u0000')
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext null

            val basePackage = processName.substringBefore(':')
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(basePackage, 0)).toString()
            }.getOrNull()

            AppInfo(pid, processName, label).also { cache[pid] = it }
        }
    }
}
