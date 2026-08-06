package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import com.example.ruzhtranslator.feature.text.TextTranslationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TextTranslationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val modelRepository = ModelRepository(FakeModelDao())
    private val fakeSettingsRepo = FakeSettingsRepository()
    private val fakeHistoryRepo = fakeHistoryRepository()
    private val fakeTtsCoordinator = FakeTtsCoordinator()

    private lateinit var localEngine: LocalTranslationEngine
    private lateinit var onlineEngine: OpenAiCompatibleTranslationEngine
    private lateinit var translationRouter: TranslationRouter

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        localEngine = LocalTranslationEngine(modelRepository, dispatcher = testDispatcher)
        onlineEngine = OpenAiCompatibleTranslationEngine(fakeSettingsRepo)
        translationRouter = TranslationRouter(localEngine, onlineEngine, fakeSettingsRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun textTranslationViewModel_onSourceTextChange_updatesState() = runTest {
        val viewModel = TextTranslationViewModel(translationRouter, fakeSettingsRepo, fakeHistoryRepo, fakeTtsCoordinator)
        testScheduler.advanceUntilIdle()

        viewModel.onSourceTextChange("Привет")

        assertEquals("Привет", viewModel.uiState.value.sourceText)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun textTranslationViewModel_translate_blankText_setsError() = runTest {
        val viewModel = TextTranslationViewModel(translationRouter, fakeSettingsRepo, fakeHistoryRepo, fakeTtsCoordinator)
        testScheduler.advanceUntilIdle()

        viewModel.onSourceTextChange("   ")
        viewModel.translate()

        assertEquals("Введите текст для перевода", viewModel.uiState.value.errorMessage)
    }

    @Test
    fun textTranslationViewModel_translate_validText_invokesRouter() = runTest {
        val viewModel = TextTranslationViewModel(translationRouter, fakeSettingsRepo, fakeHistoryRepo, fakeTtsCoordinator)
        testScheduler.advanceUntilIdle()

        viewModel.onSourceTextChange("Привет")
        viewModel.translate()
        testScheduler.advanceUntilIdle()

        assertEquals("Привет", viewModel.uiState.value.sourceText)
        assertNotNull(viewModel.uiState.value.translatedText)
    }

    @Test
    fun textTranslationViewModel_clearText_resetsFields() = runTest {
        val viewModel = TextTranslationViewModel(translationRouter, fakeSettingsRepo, fakeHistoryRepo, fakeTtsCoordinator)
        testScheduler.advanceUntilIdle()

        viewModel.onSourceTextChange("Привет")
        viewModel.clearText()

        assertEquals("", viewModel.uiState.value.sourceText)
        assertEquals("", viewModel.uiState.value.translatedText)
        assertNull(viewModel.uiState.value.errorMessage)
    }
}
