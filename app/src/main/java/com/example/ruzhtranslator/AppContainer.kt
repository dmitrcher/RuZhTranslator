package com.example.ruzhtranslator

import android.content.Context
import com.example.ruzhtranslator.core.database.*
import com.example.ruzhtranslator.core.dispatchers.AppDispatchers
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.ModelProvisioningManager
import com.example.ruzhtranslator.core.resource.DefaultResourceBudgetManager
import com.example.ruzhtranslator.core.resource.ResourceBudgetManager
import com.example.ruzhtranslator.core.scope.*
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
    val dispatchers: AppDispatchers
    val resourceBudgetManager: ResourceBudgetManager
    val secretStore: SecretStore
    val settingsRepository: SettingsRepository
    val translationHistoryRepository: TranslationHistoryRepository
    val modelRepository: ModelRepository
    val modelManager: ModelManager
    val modelProvisioningManager: ModelProvisioningManager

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

    val ttsCoordinator: TtsCoordinator

    val screenTranslationCoordinator: ScreenTranslationCoordinator
    val voiceTranslationCoordinator: VoiceTranslationCoordinator

    fun createTranslationSession(): TranslationSessionScope
    fun createVoiceSession(): VoiceSessionScope
    fun createOverlaySession(): OverlaySessionScope
}

class DefaultAppContainer(
    override val context: Context,
    override val dispatchers: AppDispatchers = AppDispatchers(),
    override val resourceBudgetManager: ResourceBudgetManager = DefaultResourceBudgetManager()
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

    override val modelProvisioningManager: ModelProvisioningManager by lazy {
        ModelProvisioningManager(context, modelRepository)
    }

    override val localTranslationEngine: LocalTranslationEngine by lazy {
        LocalTranslationEngine(modelRepository, dispatcher = dispatchers.inference)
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

    override val ttsCoordinator: TtsCoordinator by lazy {
        TtsCoordinator(context)
    }

    override val screenTranslationCoordinator: ScreenTranslationCoordinator by lazy {
        ScreenTranslationCoordinator(ocrRouter, translationRouter)
    }

    override val voiceTranslationCoordinator: VoiceTranslationCoordinator by lazy {
        VoiceTranslationCoordinator(asrRouter, translationRouter, ttsCoordinator, audioCaptureManager, settingsRepository, translationHistoryRepository)
    }

    override fun createTranslationSession(): TranslationSessionScope {
        return TranslationSessionScope(translationRouter = translationRouter)
    }

    override fun createVoiceSession(): VoiceSessionScope {
        return VoiceSessionScope(voiceCoordinator = voiceTranslationCoordinator)
    }

    override fun createOverlaySession(): OverlaySessionScope {
        return OverlaySessionScope(
            ocrRouter = ocrRouter,
            screenTranslationCoordinator = screenTranslationCoordinator
        )
    }
}
