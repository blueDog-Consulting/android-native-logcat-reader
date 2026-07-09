// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.bluedog.androidmateriallogcat.ui.SetupScreen
import org.junit.Rule
import org.junit.Test

class SetupRoutingTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun setup_screen_shows_grant_command() {
        composeRule.setContent {
            SetupScreen(packageName = "dev.bluedog.androidmateriallogcat", onRecheck = {})
        }
        composeRule.onNodeWithText("Grant log access").assertIsDisplayed()
        composeRule.onNodeWithText("Copy command").assertIsDisplayed()
    }
}
