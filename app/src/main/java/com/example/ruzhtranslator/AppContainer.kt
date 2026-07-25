package com.example.ruzhtranslator

import android.content.Context
import com.example.ruzhtranslator.core.database.*
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.security.AndroidKeystoreSecretStore
import com.example.ruzhtranslator.core.security.SecretStore
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.asr.*
import com.example.ruzhtranslator.engine.ocr.*
import com.example.ruzhtranslator.engine.translation.*
import com.example.ruzhtranslator.engine.tts.*
import com.example.ruzhtranslator.feature.modelmanager.DefaultModelManager
import com.example.ruzhtranslator.feature.modelmanager.ModelManager
import com.example.ruzhtranslator.feature.screen.ScreenTranslationCoordinator
import com.example.ruzhtranslator.feature.voice.VoiceTranslationCoordinator

interface AppContainer {
    val context: Context
    val secretStore: SecretStore
    val settingsRepository: SettingsRepository
    val translationHistoryRepository: TranslationHistoryRepository
    val modelRepository: ModelRepository
    val modelManager: ModelManager

    val localTranslationEngine: LocalTranslationEngine
    val onlineTranslationEngine: OpenAiCompatibleTranslationEngine
    val translationRouter: TranslationRouter

    val russianOcrEngine: MlKitRussianOcrEngine
    val chineseOcrEngine: MlKitChineseOcrEngine
    val imagePreprocessor: ImagePreprocessor
    val ocrRouter: OcrRouter

    val russianAsrEngine: RussianAsrEngine
    val chineseAsrEngine: ChineseAsrEngine
    val asrRouter: AsrRouter
    val audioCaptureManager: AudioCaptureManager

    val localTtsEngine: LocalTtsEngine
    val systemTtsEngine: AndroidSystemTtsEngine
    val onlineTtsEngine: OpenAiCompatibleTtsEngine
    val ttsRouter: TtsRouter

    val screenTranslationCoordinator: ScreenTranslationCoordinator
    val voiceTranslationCoordinator: VoiceTranslationCoordinator
}

class DefaultAppContainer(
    override val context: Context
) : AppContainer {

    override val secretStore: SecretStore by lazy {
        AndroidKeystoreSecretStore(context)
    }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(context, secretStore)
    }

    private val database: AppDatabase by lazy {
        AppDatabase.getInstance(context)
    }

    override val translationHistoryRepository: TranslationHistoryRepository by lazy {
        TranslationHistoryRepository(database.translationHistoryDao())
    }

    override val modelRepository: ModelRepository by lazy {
        ModelRepository(database.installedModelDao())
    }

    override val modelManager: ModelManager by lazy {
        DefaultModelManager(context, modelRepository)
    }

    override val localTranslationEngine: LocalTranslationEngine by lazy {
        LocalTranslationEngine(modelRepository)
    }

    override val onlineTranslationEngine: OpenAiCompatibleTranslationEngine by lazy {
        OpenAiCompatibleTranslationEngine(settingsRepository)
    }

    override val translationRouter: TranslationRouter by lazy {
        TranslationRouter(localTranslationEngine, onlineTranslationEngine, settingsRepository)
    }

    override val russianOcrEngine: MlKitRussianOcrEngine by lazy {
        MlKitRussianOcrEngine()
    }

    override val chineseOcrEngine: MlKitChineseOcrEngine by lazy {
        MlKitChineseOcrEngine()
    }

    override val imagePreprocessor: ImagePreprocessor by lazy {
        ImagePreprocessor()
    }

    override val ocrRouter: OcrRouter by lazy {
        OcrRouter(russianOcrEngine, chineseOcrEngine, imagePreprocessor)
    }

    override val russianAsrEngine: RussianAsrEngine by lazy {
        RussianAsrEngine(modelRepository, AndroidSystemAsrEngine(context, Language.RUSSIAN))
    }

    override val chineseAsrEngine: ChineseAsrEngine by lazy {
        ChineseAsrEngine(modelRepository, AndroidSystemAsrEngine(context, Language.CHINESE_SIMPLIFIED))
    }

    override val asrRouter: AsrRouter by lazy {
        AsrRouter(russianAsrEngine, chineseAsrEngine)
    }

    override val audioCaptureManager: AudioCaptureManager by lazy {
        AudioCaptureManager()
    }

    override val localTtsEngine: LocalTtsEngine by lazy {
        LocalTtsEngine(modelRepository)
    }

    override val systemTtsEngine: AndroidSystemTtsEngine by lazy {
        AndroidSystemTtsEngine(context)
    }

    override val onlineTtsEngine: OpenAiCompatibleTtsEngine by lazy {
        OpenAiCompatibleTtsEngine(settingsRepository)
    }

    override val ttsRouter: TtsRouter by lazy {
        TtsRouter(localTtsEngine, systemTtsEngine, onlineTtsEngine, settingsRepository)
    }

    override val screenTranslationCoordinator: ScreenTranslationCoordinator by lazy {
        ScreenTranslationCoordinator(ocrRouter, translationRouter)
    }

    override val voiceTranslationCoordinator: VoiceTranslationCoordinator by lazy {
        VoiceTranslationCoordinator(asrRouter, translationRouter, ttsRouter, audioCaptureManager)
    }
}
