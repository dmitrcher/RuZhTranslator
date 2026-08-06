package com.example.ruzhtranslator

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ruzhtranslator.core.database.AppDatabase
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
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
import com.example.ruzhtranslator.feature.voice.VoiceTranslationCoordinator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceVoiceInputTest {

    private lateinit var coordinator: VoiceTranslationCoordinator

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

        coordinator = VoiceTranslationCoordinator(
            asrRouter,
            translationRouter,
            ttsCoordinator,
            audioCapture,
            settingsRepository,
            historyRepository
        )
    }

    @Test
    fun testDevice_pushToTalkStateTransitions() = runBlocking {
        assertEquals(ConversationState.Idle, coordinator.state.value)

        // Hold button Push-to-Talk mode start
        coordinator.startListening(Language.RUSSIAN, isPushToTalk = true)

        val currentState = coordinator.state.value
        assertTrue("Device state should be Listening", currentState is ConversationState.Listening)
        val listening = currentState as ConversationState.Listening
        assertEquals(Language.RUSSIAN, listening.language)
        assertTrue("Device Push-to-Talk mode should be active", listening.isPushToTalk)

        // Stopping active recording
        coordinator.stopAll()
        assertEquals("Device state should return to Idle after stop", ConversationState.Idle, coordinator.state.value)
    }
}
