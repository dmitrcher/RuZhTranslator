package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.translation.DisabledTranslationGlossary
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.feature.text.TextTranslationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

import com.example.ruzhtranslator.core.settings.UserSettings

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceTranslationTest {

    private lateinit var testDispatcher: TestDispatcher
    private lateinit var fakeDao: FakeModelDao
    private lateinit var modelRepository: ModelRepository
    private lateinit var historyDao: TestHistoryDao
    private lateinit var historyRepository: TranslationHistoryRepository
    private lateinit var fakeSettingsRepository: FakeSettingsRepository
    private lateinit var fakeTtsCoordinator: FakeTtsCoordinator

    private lateinit var localEngine: LocalTranslationEngine
    private lateinit var onlineEngine: OpenAiCompatibleTranslationEngine
    private lateinit var translationRouter: TranslationRouter

    @Before
    fun setup() {
        testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)

        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)
        historyDao = TestHistoryDao()
        historyRepository = TranslationHistoryRepository(historyDao)
        fakeSettingsRepository = FakeSettingsRepository(initialSettings = UserSettings(engineMode = EngineMode.LOCAL_ONLY))
        fakeTtsCoordinator = FakeTtsCoordinator()

        localEngine = LocalTranslationEngine(modelRepository, DisabledTranslationGlossary, testDispatcher)
        onlineEngine = OpenAiCompatibleTranslationEngine(fakeSettingsRepository)
        translationRouter = TranslationRouter(localEngine, onlineEngine, fakeSettingsRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun case1_russianAsrResult_createsRussianToChineseTranslationRequest() = runTest {
        val viewModel = TextTranslationViewModel(
            translationRouter = translationRouter,
            settingsRepository = fakeSettingsRepository,
            historyRepository = historyRepository,
            ttsCoordinator = fakeTtsCoordinator
        )

        viewModel.onSpeechRecognized("привет", Language.RUSSIAN)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Language.RUSSIAN, state.sourceLanguage)
        assertEquals(Language.CHINESE_SIMPLIFIED, state.targetLanguage)
        assertEquals("привет", state.sourceText)
        assertNotNull(state.errorMessage)
        assertTrue(state.errorMessage!!.contains("local-ru-zh-v1"))
    }

    @Test
    fun case2_chineseAsrResult_createsChineseToRussianTranslationRequest() = runTest {
        val viewModel = TextTranslationViewModel(
            translationRouter = translationRouter,
            settingsRepository = fakeSettingsRepository,
            historyRepository = historyRepository,
            ttsCoordinator = fakeTtsCoordinator
        )

        viewModel.onSpeechRecognized("你好", Language.CHINESE_SIMPLIFIED)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(Language.CHINESE_SIMPLIFIED, state.sourceLanguage)
        assertEquals(Language.RUSSIAN, state.targetLanguage)
        assertEquals("你好", state.sourceText)
        assertNotNull(state.errorMessage)
    }

    @Test
    fun case3_recognizedText_copiedToSourceTextState() = runTest {
        val viewModel = TextTranslationViewModel(
            translationRouter = translationRouter,
            settingsRepository = fakeSettingsRepository,
            historyRepository = historyRepository,
            ttsCoordinator = fakeTtsCoordinator
        )

        viewModel.onSpeechRecognized("собака", Language.RUSSIAN)
        advanceUntilIdle()

        assertEquals("собака", viewModel.uiState.value.sourceText)
    }

    @Test
    fun case4_translationFailure_displayedAsRealTypedError() = runTest {
        fakeSettingsRepository.updateEngineMode(EngineMode.LOCAL_ONLY)

        val viewModel = TextTranslationViewModel(
            translationRouter = translationRouter,
            settingsRepository = fakeSettingsRepository,
            historyRepository = historyRepository,
            ttsCoordinator = fakeTtsCoordinator
        )

        viewModel.onSpeechRecognized("неизвестноеслово", Language.RUSSIAN)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("", state.translatedText)
        assertNotNull(state.errorMessage)
        assertTrue("Error message must contain explanation", state.errorMessage!!.contains("local-ru-zh-v1"))
    }

    @Test
    fun case5_blankAsrOutput_doesNotCallTranslationRouter() = runTest {
        val viewModel = TextTranslationViewModel(
            translationRouter = translationRouter,
            settingsRepository = fakeSettingsRepository,
            historyRepository = historyRepository,
            ttsCoordinator = fakeTtsCoordinator
        )

        viewModel.onSpeechRecognized("   ", Language.RUSSIAN)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("", state.sourceText)
        assertEquals("", state.translatedText)
        assertFalse(state.isTranslating)
    }

    @Test
    fun case6_privacyMode_blocksNetworkTranslation() = runTest {
        fakeSettingsRepository.updateEngineMode(EngineMode.ONLINE_ONLY)
        fakeSettingsRepository.updatePrivacyMode(true)

        val viewModel = TextTranslationViewModel(
            translationRouter = translationRouter,
            settingsRepository = fakeSettingsRepository,
            historyRepository = historyRepository,
            ttsCoordinator = fakeTtsCoordinator
        )

        viewModel.onSpeechRecognized("дом", Language.RUSSIAN)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("", state.translatedText)
        assertNotNull(state.errorMessage)
    }

    @Test
    fun case7_manualTextTranslationPath_returnsFailureWhenModelMissing() = runTest {
        val viewModel = TextTranslationViewModel(
            translationRouter = translationRouter,
            settingsRepository = fakeSettingsRepository,
            historyRepository = historyRepository,
            ttsCoordinator = fakeTtsCoordinator
        )

        viewModel.onSourceTextChange("книга")
        viewModel.translate()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("книга", state.sourceText)
        assertEquals("", state.translatedText)
        assertNotNull(state.errorMessage)
    }
}
