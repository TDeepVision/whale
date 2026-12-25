package com.whale.app.ui.feature.update

import com.whale.app.core.update.FakeReleases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun check(block: suspend TestScope.(FakeReleases, UpdateViewModel) -> Unit) = runTest(dispatcher) {
        val releases = FakeReleases(backgroundScope, dispatcher)
        releases.settings.updateAppSettings { it.copy(appAutoUpdate = true) }
        block(releases, UpdateViewModel(releases.checker))
    }

    @Test
    fun `a tap shows the progress, then the new version until the dialog closes`() = check { releases, viewModel ->
        viewModel.checkNow()
        viewModel.checkNow()
        assertEquals(UpdateUiState(UpdateStatus.Checking), viewModel.uiState.value)

        advanceUntilIdle()
        assertEquals(1, releases.requests.size)
        assertEquals("99.0.0", viewModel.uiState.value.offer?.version)

        viewModel.closeOffer()
        assertEquals(UpdateUiState(UpdateStatus.Available), viewModel.uiState.value)
    }

    @Test
    fun `a tap reports the latest version and a failure`() = check { releases, viewModel ->
        releases.body = FakeReleases.releaseJson("v0.0.1")
        viewModel.checkNow()
        advanceUntilIdle()
        assertEquals(UpdateUiState(UpdateStatus.UpToDate), viewModel.uiState.value)

        releases.body = null
        viewModel.checkNow()
        advanceUntilIdle()
        assertEquals(UpdateUiState(UpdateStatus.Failed), viewModel.uiState.value)
    }

    @Test
    fun `the start of the app shows a new version once, and never a failure`() = check { releases, viewModel ->
        val offline = UpdateViewModel(releases.checker)
        val answer = releases.body
        releases.body = null
        offline.onAppStart()
        advanceUntilIdle()
        assertEquals(UpdateUiState(), offline.uiState.value)

        releases.body = answer
        viewModel.onAppStart()
        viewModel.onAppStart()
        advanceUntilIdle()
        assertEquals("99.0.0", viewModel.uiState.value.offer?.version)
        assertEquals(2, releases.requests.size)

        viewModel.closeOffer()
        assertNull(viewModel.uiState.value.offer)
    }
}
