package com.example.ruzhtranslator

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ruzhtranslator.core.database.AppDatabase
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.security.AndroidKeystoreSecretStore
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.asr.AsrRouter
import com.example.ruzhtranslator.engine.asr.AudioCaptureManager
import com.example.ruzhtranslator.engine.asr.ChineseAsrEngine
import com.example.ruzhtranslator.engine.asr.RussianAsrEngine
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import com.example.ruzhtranslator.feature.voice.ConversationState
import com.example.ruzhtranslator.feature.voice.DialogueTranslationViewModel
import com.example.ruzhtranslator.feature.voice.VoiceTranslationCoordinator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceDialogueVoiceHoldTest {

    private lateinit var viewModel: DialogueTranslationViewModel

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.getInstance(context)
        val secretStore = AndroidKeystoreSecretStore(context)
        val settingsRepository = SettingsRepository(context, secretStore)
        val historyRepository = TranslationHistoryRepository(db.translationHistoryDao())

        val modelRepository = com.example.ruzhtranslator.core.database.ModelRepository(db.installedModelDao())
        val localEngine = LocalTranslationEngine(modelRepository)
        val onlineEngine = OpenAiCompatibleTranslationEngine(settingsRepository)
        val translationRouter = TranslationRouter(localEngine, onlineEngine, settingsRepository)

        val ruAsr = RussianAsrEngine(modelRepository)
        val zhAsr = ChineseAsrEngine(modelRepository)
        val asrRouter = AsrRouter(ruAsr, zhAsr)

        val audioCapture = AudioCaptureManager()
        val ttsCoordinator = object : TtsCoordinator() {}

        val coordinator = VoiceTranslationCoordinator(
            asrRouter,
            translationRouter,
            ttsCoordinator,
            audioCapture,
            settingsRepository,
            historyRepository
        )

        viewModel = DialogueTranslationViewModel(coordinator)
    }

    @Test
    fun testDevice_dialogueButtonHold_pushToTalkMode() = runBlocking {
        assertEquals(ConversationState.Idle, viewModel.state.value)

        // Russian speaker Push-to-Talk hold test
        viewModel.startListening(Language.RUSSIAN, isPushToTalk = true)
        val ruState = viewModel.state.value
        assertTrue("Device dialogue Russian state should be Listening", ruState is ConversationState.Listening)
        assertTrue("isPushToTalk flag should be true during hold", (ruState as ConversationState.Listening).isPushToTalk)

        viewModel.stopAndProcess()
        viewModel.stop()
        assertEquals(ConversationState.Idle, viewModel.state.value)

        // Chinese speaker Push-to-Talk hold test
        viewModel.startListening(Language.CHINESE_SIMPLIFIED, isPushToTalk = true)
        val zhState = viewModel.state.value
        assertTrue("Device dialogue Chinese state should be Listening", zhState is ConversationState.Listening)
        assertTrue("isPushToTalk flag should be true during hold", (zhState as ConversationState.Listening).isPushToTalk)

        viewModel.stopAndProcess()
        viewModel.stop()
        assertEquals(ConversationState.Idle, viewModel.state.value)
    }
}
