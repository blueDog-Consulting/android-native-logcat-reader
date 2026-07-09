// Copyright (c) 2026 blueDog Consulting, LLC.
// SPDX-License-Identifier: MIT

package dev.bluedog.androidmateriallogcat.ui

import app.cash.turbine.test
import dev.bluedog.androidmateriallogcat.data.AppInfo
import dev.bluedog.androidmateriallogcat.data.LogcatSource
import dev.bluedog.androidmateriallogcat.data.PackageResolver
import dev.bluedog.androidmateriallogcat.model.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LogViewModelTest {
    // Share one scheduler between Main and runTest so runTest advances the ViewModel's
    // coroutines (including the sample() throttle's virtual delay).
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val lines = listOf(
        "09-08 12:00:00.000  100  100 I TagA: alpha",
        "09-08 12:00:00.001  100  100 E TagA: beta error",
        "09-08 12:00:00.002  200  200 D TagB: gamma",
    )

    private val fakeSource = object : LogcatSource {
        override fun logLines(): Flow<String> = lines.asFlow()
    }
    private val fakeResolver = object : PackageResolver {
        override suspend fun resolve(pid: Int): AppInfo? =
            AppInfo(pid, "proc$pid", "App $pid")
    }

    @Test fun collects_and_exposes_all_entries_by_default() = runTest(dispatcher) {
        val vm = LogViewModel(fakeSource, fakeResolver)
        vm.start()
        vm.uiState.test {
            var state = awaitItem()
            while (state.entries.size < 3) state = awaitItem()
            assertEquals(3, state.entries.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun error_level_filter_narrows_entries() = runTest(dispatcher) {
        val vm = LogViewModel(fakeSource, fakeResolver)
        vm.start()
        vm.uiState.test {
            while (awaitItem().entries.size < 3) { /* drain until buffered */ }
            vm.setFilter(dev.bluedog.androidmateriallogcat.model.LogFilter(minLevel = LogLevel.ERROR))
            var state = awaitItem()
            while (state.filter.minLevel != LogLevel.ERROR) state = awaitItem()
            assertEquals(1, state.entries.size)
            assertEquals(LogLevel.ERROR, state.entries.first().level)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun clear_empties_entries() = runTest(dispatcher) {
        val vm = LogViewModel(fakeSource, fakeResolver)
        vm.start()
        vm.uiState.test {
            while (awaitItem().entries.size < 3) { /* drain */ }
            vm.clear()
            var state = awaitItem()
            while (state.entries.isNotEmpty()) state = awaitItem()
            assertTrue(state.entries.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
