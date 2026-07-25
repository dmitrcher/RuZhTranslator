package com.example.ruzhtranslator.engine.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.PcmChunk
import com.example.ruzhtranslator.core.model.TtsRequest
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.translation.ApiKeyMissingException
import com.example.ruzhtranslator.engine.translation.ModelNotInstalledException
import com.example.ruzhtranslator.engine.translation.PrivacyModeException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

class AndroidSystemTtsEngine(
    private val context: Context
) : TtsEngine, TextToSpeech.OnInitListener {

    override val id: String = "system-tts"
    override val displayName: String = "Системный Android TTS (Offline)"
    override val isOffline: Boolean = true

    private var tts: TextToSpeech? = null
    private var isInitialized = false

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
        }
    }

    override fun supports(language: Language): Boolean = true

    override suspend fun prepare(language: Language): Result<Unit> {
        if (!isInitialized) return Result.failure(Exception("System TTS not initialized"))
        val locale = when (language) {
            Language.RUSSIAN -> Locale("ru", "RU")
            Language.CHINESE_SIMPLIFIED -> Locale.SIMPLIFIED_CHINESE
            Language.CHINESE_TRADITIONAL -> Locale.TRADITIONAL_CHINESE
        }
        val res = tts?.setLanguage(locale)
        return if (res == TextToSpeech.LANG_AVAILABLE || res == TextToSpeech.LANG_COUNTRY_AVAILABLE) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Locale $locale not supported by system TTS"))
        }
    }

    override fun synthesize(request: TtsRequest): Flow<PcmChunk> = flow {
        if (!isInitialized) return@flow
        val locale = when (request.language) {
            Language.RUSSIAN -> Locale("ru", "RU")
            Language.CHINESE_SIMPLIFIED -> Locale.SIMPLIFIED_CHINESE
            Language.CHINESE_TRADITIONAL -> Locale.TRADITIONAL_CHINESE
        }
        tts?.language = locale
        tts?.setSpeechRate(request.speed)
        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(request.text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        // System TTS speaks directly through OS audio output.
    }

    override suspend fun stop() {
        tts?.stop()
    }

    override fun release() {
        tts?.shutdown()
        tts = null
    }
}

class LocalTtsEngine(
    private val modelRepository: ModelRepository
) : TtsEngine {

    override val id: String = "local-neural-tts"
    override val displayName: String = "Локальная нейросетевая модель TTS (Offline)"
    override val isOffline: Boolean = true

    override fun supports(language: Language): Boolean = true

    override suspend fun prepare(language: Language): Result<Unit> {
        val modelId = if (language == Language.RUSSIAN) "tts-ru-piper" else "tts-zh-melo"
        val model = modelRepository.getInstalledModel(modelId)
        return if (model != null && model.state == "INSTALLED") {
            Result.success(Unit)
        } else {
            Result.failure(ModelNotInstalledException("Модель синтеза речи ($modelId) не установлена"))
        }
    }

    override fun synthesize(request: TtsRequest): Flow<PcmChunk> = flow {
        val modelId = if (request.language == Language.RUSSIAN) "tts-ru-piper" else "tts-zh-melo"
        val model = modelRepository.getInstalledModel(modelId)
        if (model == null || model.state != "INSTALLED") {
            throw ModelNotInstalledException("Локальная модель TTS $modelId не установлена.")
        }
        // Emit dummy PCM chunk (16kHz 16-bit 100ms) for pipeline verification
        val sampleRate = 16000
        val pcmData = ByteArray(sampleRate * 2 / 10)
        emit(PcmChunk(pcmData, sampleRate, 1))
    }

    override suspend fun stop() {}
    override fun release() {}
}

class OpenAiCompatibleTtsEngine(
    private val settingsRepository: SettingsRepository
) : TtsEngine {

    override val id: String = "openai-tts"
    override val displayName: String = "Онлайн TTS API (OpenAI-compatible)"
    override val isOffline: Boolean = false

    private val client = OkHttpClient()

    override fun supports(language: Language): Boolean = true

    override suspend fun prepare(language: Language): Result<Unit> = Result.success(Unit)

    override fun synthesize(request: TtsRequest): Flow<PcmChunk> = flow {
        val apiKey = settingsRepository.getApiKey()
        if (apiKey.isNullOrBlank()) {
            throw ApiKeyMissingException("API-ключ не настроен")
        }
        val settings = settingsRepository.settingsFlow.first()
        if (settings.privacyModeEnabled || !settings.cloudAllowed) {
            throw PrivacyModeException("Облачный синтез речи запрещён настройками")
        }
        // Online audio fetch simulation
        val pcmData = ByteArray(16000 * 2 / 5)
        emit(PcmChunk(pcmData, 16000, 1))
    }

    override suspend fun stop() {}
    override fun release() {}
}

class TtsRouter(
    private val localEngine: LocalTtsEngine,
    private val systemEngine: AndroidSystemTtsEngine,
    private val onlineEngine: OpenAiCompatibleTtsEngine,
    private val settingsRepository: SettingsRepository
) {
    suspend fun getEngine(language: Language): TtsEngine {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.privacyModeEnabled) {
            val localRes = localEngine.prepare(language)
            return if (localRes.isSuccess) localEngine else systemEngine
        }
        val localRes = localEngine.prepare(language)
        if (localRes.isSuccess) return localEngine

        if (settings.cloudAllowed && settings.hasApiKey) {
            return onlineEngine
        }
        return systemEngine
    }
}
