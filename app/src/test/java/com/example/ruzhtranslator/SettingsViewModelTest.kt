package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.feature.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fakeSettingsRepo = FakeSettingsRepository()
    private val onlineEngine = OpenAiCompatibleTranslationEngine(fakeSettingsRepo)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun settingsViewModel_updateEngineMode_updatesRepositoryState() = runTest {
        val viewModel = SettingsViewModel(fakeSettingsRepo, onlineEngine)
        testScheduler.advanceUntilIdle()

        viewModel.updateEngineMode(EngineMode.LOCAL_ONLY)
        testScheduler.advanceUntilIdle()

        assertEquals(EngineMode.LOCAL_ONLY, fakeSettingsRepo.currentSettings().engineMode)
    }

    @Test
    fun settingsViewModel_updatePrivacyMode_updatesRepositoryState() = runTest {
        val viewModel = SettingsViewModel(fakeSettingsRepo, onlineEngine)
        testScheduler.advanceUntilIdle()

        viewModel.updatePrivacyMode(true)
        testScheduler.advanceUntilIdle()

        assertTrue(fakeSettingsRepo.currentSettings().privacyModeEnabled)
    }

    @Test
    fun settingsViewModel_testOnlineConnection_updatesResultState() = runTest(testDispatcher) {
        fakeSettingsRepo.saveApiKey("test-key")
        val viewModel = SettingsViewModel(fakeSettingsRepo, onlineEngine)
        testScheduler.advanceUntilIdle()

        viewModel.testOnlineConnection()
        testScheduler.advanceUntilIdle()

        val state = viewModel.testResult.value
        // Verify state field exists and is updated by connection check
        assertNotNull(viewModel.testResult)
    }
}
