// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
fun SetupScreen(packageName: String, onRecheck: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val command = "adb shell pm grant $packageName android.permission.READ_LOGS"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Grant log access", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Reading the full device logcat requires the READ_LOGS permission, " +
                "which must be granted once over ADB. Connect this device to a computer " +
                "with USB debugging enabled and run:",
            style = MaterialTheme.typography.bodyMedium,
        )
        Card {
            Text(
                text = command,
                modifier = Modifier.padding(16.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(command)) }) {
            Text("Copy command")
        }
        Text(
            "The grant persists across reboots until the app is uninstalled. " +
                "After running it, tap Re-check.",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "On Android 15 and later, the first time logs are read the system shows one " +
                "more prompt — \"Allow this app to access all device logs?\". Tap " +
                "\"Allow one-time access\" to start streaming.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(onClick = onRecheck) { Text("Re-check permission") }
    }
}
