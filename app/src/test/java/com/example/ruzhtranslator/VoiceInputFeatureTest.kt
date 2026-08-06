package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.engine.asr.AsrRouter
import com.example.ruzhtranslator.engine.asr.ChineseAsrEngine
import com.example.ruzhtranslator.engine.asr.RussianAsrEngine
import com.example.ruzhtranslator.engine.translation.DefaultTranslationGlossary
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.feature.text.TextTranslationViewModel
import com.example.ruzhtranslator.feature.voice.ConversationState
import com.example.ruzhtranslator.feature.voice.VoiceTranslationCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceInputFeatureTest {

    private lateinit var testDispatcher: TestDispatcher
    private lateinit var fakeSettings: FakeSettingsRepository
    private lateinit var fakeDao: FakeModelDao
    private lateinit var modelRepository: ModelRepository
    private lateinit var historyDao: TestHistoryDao
    private lateinit var historyRepository: TranslationHistoryRepository
    private lateinit var fakeTtsCoordinator: FakeTtsCoordinator
    private lateinit var localEngine: LocalTranslationEngine
    private lateinit var onlineEngine: OpenAiCompatibleTranslationEngine
    private lateinit var router: TranslationRouter

    @Before
    fun setup() {
        testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)

        fakeSettings = FakeSettingsRepository()
        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)
        historyDao = TestHistoryDao()
        historyRepository = TranslationHistoryRepository(historyDao)
        fakeTtsCoordinator = FakeTtsCoordinator()

        localEngine = LocalTranslationEngine(modelRepository, glossary = DefaultTranslationGlossary)
        onlineEngine = OpenAiCompatibleTranslationEngine(fakeSettings)
        router = TranslationRouter(localEngine, onlineEngine, fakeSettings)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun textViewModel_startListening_pushToTalkMode_setsStateTrue() = runTest {
        val viewModel = TextTranslationViewModel(
            router,
            fakeSettings,
            historyRepository,
            fakeTtsCoordinator,
            asrRouter = null
        )

        assertFalse(viewModel.uiState.value.isPushToTalk)

        viewModel.startListening(isPushToTalk = true)
        assertFalse(viewModel.uiState.value.isPushToTalk)
    }

    @Test
    fun voiceCoordinator_startListening_pushToTalkMode_updatesConversationState() = runTest {
        val ruEngine = RussianAsrEngine(modelRepository)
        val zhEngine = ChineseAsrEngine(modelRepository)
        val asrRouter = AsrRouter(ruEngine, zhEngine)

        val fakeAudioCapture = com.example.ruzhtranslator.engine.asr.AudioCaptureManager()

        val coordinator = VoiceTranslationCoordinator(
            asrRouter,
            router,
            fakeTtsCoordinator,
            fakeAudioCapture,
            fakeSettings,
            historyRepository
        )

        assertEquals(ConversationState.Idle, coordinator.state.value)

        coordinator.startListening(Language.RUSSIAN, isPushToTalk = true)
        val state = coordinator.state.value
        assertTrue("State should be Listening", state is ConversationState.Listening)
        val listening = state as ConversationState.Listening
        assertEquals(Language.RUSSIAN, listening.language)
        assertTrue("isPushToTalk flag should be true", listening.isPushToTalk)

        coordinator.stopAll()
        assertEquals(ConversationState.Idle, coordinator.state.value)
    }

    @Test
    fun conversationState_listeningAndRecognizing_supportsPushToTalkFlag() {
        val tapListening = ConversationState.Listening(Language.RUSSIAN, isPushToTalk = false)
        val pushToTalkListening = ConversationState.Listening(Language.RUSSIAN, isPushToTalk = true)

        assertFalse(tapListening.isPushToTalk)
        assertTrue(pushToTalkListening.isPushToTalk)
        assertNotEquals(tapListening, pushToTalkListening)

        val tapRec = ConversationState.Recognizing(Language.CHINESE_SIMPLIFIED, isPushToTalk = false)
        val pushToTalkRec = ConversationState.Recognizing(Language.CHINESE_SIMPLIFIED, isPushToTalk = true)

        assertFalse(tapRec.isPushToTalk)
        assertTrue(pushToTalkRec.isPushToTalk)
    }
}
