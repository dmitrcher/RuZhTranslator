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
import com.example.ruzhtranslator.feature.voice.ConversationState
import com.example.ruzhtranslator.feature.voice.DialogueTranslationViewModel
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
class DialogueVoiceHoldTest {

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
    fun dialogueViewModel_russianSpeaker_pushToTalkStartAndRelease_updatesState() = runTest {
        val ruAsr = RussianAsrEngine(modelRepository)
        val zhAsr = ChineseAsrEngine(modelRepository)
        val asrRouter = AsrRouter(ruAsr, zhAsr)
        val audioCapture = com.example.ruzhtranslator.engine.asr.AudioCaptureManager()

        val coordinator = VoiceTranslationCoordinator(
            asrRouter,
            router,
            fakeTtsCoordinator,
            audioCapture,
            fakeSettings,
            historyRepository
        )

        val viewModel = DialogueTranslationViewModel(coordinator)

        assertEquals(ConversationState.Idle, viewModel.state.value)

        // Holding button down starts Push-to-Talk recording
        viewModel.startListening(Language.RUSSIAN, isPushToTalk = true)

        val state = viewModel.state.value
        assertTrue("State should be Listening", state is ConversationState.Listening)
        val listeningState = state as ConversationState.Listening
        assertEquals(Language.RUSSIAN, listeningState.language)
        assertTrue("isPushToTalk flag must be true during button hold", listeningState.isPushToTalk)

        // Releasing button stops recording and triggers process
        viewModel.stopAndProcess()

        viewModel.stop()
        assertEquals(ConversationState.Idle, viewModel.state.value)
    }

    @Test
    fun dialogueViewModel_chineseSpeaker_pushToTalkStartAndRelease_updatesState() = runTest {
        val ruAsr = RussianAsrEngine(modelRepository)
        val zhAsr = ChineseAsrEngine(modelRepository)
        val asrRouter = AsrRouter(ruAsr, zhAsr)
        val audioCapture = com.example.ruzhtranslator.engine.asr.AudioCaptureManager()

        val coordinator = VoiceTranslationCoordinator(
            asrRouter,
            router,
            fakeTtsCoordinator,
            audioCapture,
            fakeSettings,
            historyRepository
        )

        val viewModel = DialogueTranslationViewModel(coordinator)

        // Holding button down for Chinese speaker starts Push-to-Talk recording
        viewModel.startListening(Language.CHINESE_SIMPLIFIED, isPushToTalk = true)

        val state = viewModel.state.value
        assertTrue("State should be Listening", state is ConversationState.Listening)
        val listeningState = state as ConversationState.Listening
        assertEquals(Language.CHINESE_SIMPLIFIED, listeningState.language)
        assertTrue("isPushToTalk flag must be true during button hold", listeningState.isPushToTalk)

        viewModel.stopAndProcess()

        viewModel.stop()
        assertEquals(ConversationState.Idle, viewModel.state.value)
    }

    @Test
    fun dialogueViewModel_shortTap_startsStandardTapToTalkListening() = runTest {
        val ruAsr = RussianAsrEngine(modelRepository)
        val zhAsr = ChineseAsrEngine(modelRepository)
        val asrRouter = AsrRouter(ruAsr, zhAsr)
        val audioCapture = com.example.ruzhtranslator.engine.asr.AudioCaptureManager()

        val coordinator = VoiceTranslationCoordinator(
            asrRouter,
            router,
            fakeTtsCoordinator,
            audioCapture,
            fakeSettings,
            historyRepository
        )

        val viewModel = DialogueTranslationViewModel(coordinator)

        // Short tap starts standard non-Push-to-Talk listening
        viewModel.startListening(Language.RUSSIAN, isPushToTalk = false)

        val state = viewModel.state.value
        assertTrue("State should be Listening", state is ConversationState.Listening)
        val listeningState = state as ConversationState.Listening
        assertEquals(Language.RUSSIAN, listeningState.language)
        assertFalse("isPushToTalk flag must be false for short tap", listeningState.isPushToTalk)
    }
}
