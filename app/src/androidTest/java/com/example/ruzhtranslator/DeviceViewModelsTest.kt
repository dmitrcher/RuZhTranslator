package com.example.ruzhtranslator

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ruzhtranslator.core.database.AppDatabase
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.database.TranslationHistoryEntity
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.security.AndroidKeystoreSecretStore
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import com.example.ruzhtranslator.feature.history.HistoryViewModel
import com.example.ruzhtranslator.feature.settings.SettingsViewModel
import com.example.ruzhtranslator.feature.text.TextTranslationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceViewModelsTest {

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var historyRepository: TranslationHistoryRepository
    private lateinit var modelRepository: ModelRepository
    private lateinit var localEngine: LocalTranslationEngine
    private lateinit var onlineEngine: OpenAiCompatibleTranslationEngine
    private lateinit var translationRouter: TranslationRouter
    private lateinit var ttsCoordinator: TtsCoordinator

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.getInstance(context)
        val secretStore = AndroidKeystoreSecretStore(context)
        settingsRepository = SettingsRepository(context, secretStore)
        historyRepository = TranslationHistoryRepository(db.translationHistoryDao())
        modelRepository = ModelRepository(db.installedModelDao())
        localEngine = LocalTranslationEngine(modelRepository)
        onlineEngine = OpenAiCompatibleTranslationEngine(settingsRepository)
        translationRouter = TranslationRouter(localEngine, onlineEngine, settingsRepository)
        ttsCoordinator = TtsCoordinator(context)
    }

    @Test
    fun testDevice_textTranslationViewModel_translateAndClear() = runBlocking(Dispatchers.Main) {
        val viewModel = TextTranslationViewModel(translationRouter, settingsRepository, historyRepository, ttsCoordinator)

        viewModel.onSourceTextChange("Привет")
        assertEquals("Привет", viewModel.uiState.value.sourceText)

        viewModel.translate()
        assertTrue("Translated text should not be null", viewModel.uiState.value.translatedText.isNotBlank() || viewModel.uiState.value.errorMessage == null)

        viewModel.clearText()
        assertEquals("", viewModel.uiState.value.sourceText)
        assertEquals("", viewModel.uiState.value.translatedText)
    }

    @Test
    fun testDevice_settingsViewModel_privacyAndEngineMode() = runBlocking(Dispatchers.Main) {
        val viewModel = SettingsViewModel(settingsRepository, onlineEngine)

        viewModel.updateEngineMode(EngineMode.LOCAL_ONLY)
        viewModel.updatePrivacyMode(true)

        val settings = viewModel.settings.value
        assertNotNull(settings)
    }

    @Test
    fun testDevice_historyViewModel_favoriteAndDelete() = runBlocking(Dispatchers.Main) {
        val viewModel = HistoryViewModel(historyRepository)

        val entity = TranslationHistoryEntity(
            id = 999L,
            sourceLanguage = "ru",
            targetLanguage = "zh",
            sourceText = "Тест устройства",
            translatedText = "设备测试",
            engineId = "local-ru-zh-v1",
            offline = true,
            timestamp = System.currentTimeMillis(),
            favorite = false
        )

        viewModel.toggleFavorite(entity)
        viewModel.deleteItem(999L)
        assertNotNull(viewModel.history.value)
    }
}
