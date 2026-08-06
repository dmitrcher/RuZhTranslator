package com.example.ruzhtranslator.di

import android.content.Context
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.dispatchers.AppDispatchers
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.ModelProvisioningManager
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.asr.*
import com.example.ruzhtranslator.engine.capture.Screenshotter
import com.example.ruzhtranslator.engine.ocr.*
import com.example.ruzhtranslator.engine.translation.*
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import com.example.ruzhtranslator.feature.modelmanager.DefaultModelManager
import com.example.ruzhtranslator.feature.modelmanager.ModelManager
import com.example.ruzhtranslator.feature.screen.ScreenTranslationCoordinator
import com.example.ruzhtranslator.feature.voice.VoiceTranslationCoordinator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object EngineModule {

    @Provides
    @Singleton
    fun provideModelManager(
        @ApplicationContext context: Context,
        modelRepository: ModelRepository
    ): ModelManager = DefaultModelManager(context, modelRepository)

    @Provides
    @Singleton
    fun provideModelProvisioningManager(
        @ApplicationContext context: Context,
        modelRepository: ModelRepository
    ): ModelProvisioningManager = ModelProvisioningManager(context, modelRepository)

    @Provides
    @Singleton
    fun provideLocalTranslationEngine(
        modelRepository: ModelRepository,
        dispatchers: AppDispatchers
    ): LocalTranslationEngine = LocalTranslationEngine(modelRepository, dispatcher = dispatchers.inference)

    @Provides
    @Singleton
    fun provideOnlineTranslationEngine(
        settingsRepository: SettingsRepository
    ): OpenAiCompatibleTranslationEngine = OpenAiCompatibleTranslationEngine(settingsRepository)

    @Provides
    @Singleton
    fun provideTranslationRouter(
        localEngine: LocalTranslationEngine,
        onlineEngine: OpenAiCompatibleTranslationEngine,
        settingsRepository: SettingsRepository
    ): TranslationRouter = TranslationRouter(localEngine, onlineEngine, settingsRepository)

    @Provides
    @Singleton
    fun provideRussianOcrEngine(): MlKitRussianOcrEngine = MlKitRussianOcrEngine()

    @Provides
    @Singleton
    fun provideChineseOcrEngine(): MlKitChineseOcrEngine = MlKitChineseOcrEngine()

    @Provides
    @Singleton
    fun provideImagePreprocessor(): ImagePreprocessor = ImagePreprocessor()

    @Provides
    @Singleton
    fun provideOcrRouter(
        russianOcrEngine: MlKitRussianOcrEngine,
        chineseOcrEngine: MlKitChineseOcrEngine,
        imagePreprocessor: ImagePreprocessor
    ): OcrRouter = OcrRouter(russianOcrEngine, chineseOcrEngine, imagePreprocessor)

    @Provides
    @Singleton
    fun provideRussianAsrEngine(
        @ApplicationContext context: Context,
        modelRepository: ModelRepository
    ): RussianAsrEngine = RussianAsrEngine(modelRepository, AndroidSystemAsrEngine(context, Language.RUSSIAN))

    @Provides
    @Singleton
    fun provideChineseAsrEngine(
        @ApplicationContext context: Context,
        modelRepository: ModelRepository
    ): ChineseAsrEngine = ChineseAsrEngine(modelRepository, AndroidSystemAsrEngine(context, Language.CHINESE_SIMPLIFIED))

    @Provides
    @Singleton
    fun provideAsrRouter(
        russianAsrEngine: RussianAsrEngine,
        chineseAsrEngine: ChineseAsrEngine
    ): AsrRouter = AsrRouter(russianAsrEngine, chineseAsrEngine)

    @Provides
    @Singleton
    fun provideAudioCaptureManager(): AudioCaptureManager = AudioCaptureManager()

    @Provides
    @Singleton
    fun provideTtsCoordinator(
        @ApplicationContext context: Context
    ): TtsCoordinator = TtsCoordinator(context)

    @Provides
    @Singleton
    fun provideScreenTranslationCoordinator(
        ocrRouter: OcrRouter,
        translationRouter: TranslationRouter
    ): ScreenTranslationCoordinator = ScreenTranslationCoordinator(ocrRouter, translationRouter)

    @Provides
    @Singleton
    fun provideVoiceTranslationCoordinator(
        asrRouter: AsrRouter,
        translationRouter: TranslationRouter,
        ttsCoordinator: TtsCoordinator,
        audioCaptureManager: AudioCaptureManager,
        settingsRepository: SettingsRepository,
        historyRepository: com.example.ruzhtranslator.core.database.TranslationHistoryRepository
    ): VoiceTranslationCoordinator = VoiceTranslationCoordinator(
        asrRouter, translationRouter, ttsCoordinator, audioCaptureManager, settingsRepository, historyRepository
    )
}
