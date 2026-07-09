// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

interface PermissionChecker {
    fun hasReadLogs(): Boolean
}

class ContextPermissionChecker(private val context: Context) : PermissionChecker {
    override fun hasReadLogs(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_LOGS) ==
            PackageManager.PERMISSION_GRANTED
}
