package com.example.ruzhtranslator.engine.asr

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.AsrPartialResult
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.util.AppLogger
import com.example.ruzhtranslator.engine.translation.ModelNotInstalledException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.util.Locale

class AndroidSystemAsrEngine(
    private val context: Context,
    override val language: Language
) : AsrEngine {
    override val id: String = "system-asr-${language.name.lowercase()}"
    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var isPushToTalk: Boolean = false
    @Volatile private var isReleased: Boolean = true
    private val accumulatedText = StringBuilder()

    override suspend fun prepare(): Result<Unit> = withContext(Dispatchers.Main) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            AppLogger.e("AndroidSystemAsrEngine", "SpeechRecognizer.isRecognitionAvailable = false")
            return@withContext Result.failure(Exception("Системное распознавание речи недоступно на данном устройстве"))
        }
        Result.success(Unit)
    }

    override fun recognize(audioFrames: Flow<ByteArray>, isPushToTalk: Boolean): Flow<AsrPartialResult> = callbackFlow {
        val languageTag = when (language) {
            Language.RUSSIAN -> "ru-RU"
            Language.CHINESE_SIMPLIFIED -> "zh-CN"
            Language.CHINESE_TRADITIONAL -> "zh-TW"
        }

        this@AndroidSystemAsrEngine.isPushToTalk = isPushToTalk
        this@AndroidSystemAsrEngine.isReleased = !isPushToTalk
        this@AndroidSystemAsrEngine.accumulatedText.setLength(0)

        AppLogger.i("AndroidSystemAsrEngine", "Запуск распознавания речи для языка: $languageTag (isPushToTalk=$isPushToTalk)")

        fun createIntent(preferOffline: Boolean): Intent {
            return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf(languageTag))
                if (isPushToTalk) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 600000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 600000L)
                }
                if (preferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
        }

        var triedFallback = false

        fun startListeningWithRecognizer(useOnDevice: Boolean, preferOffline: Boolean) {
            mainHandler.post {
                try {
                    speechRecognizer?.stopListening()
                    speechRecognizer?.destroy()
                    speechRecognizer = null
                } catch (_: Exception) {}

                mainHandler.postDelayed({
                    try {
                        val recognizer = if (useOnDevice && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                            AppLogger.i("AndroidSystemAsrEngine", "Создаём OnDeviceSpeechRecognizer ($languageTag)")
                            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                        } else {
                            AppLogger.i("AndroidSystemAsrEngine", "Создаём стандартный SpeechRecognizer ($languageTag)")
                            SpeechRecognizer.createSpeechRecognizer(context)
                        }
                        speechRecognizer = recognizer

                        val listener = object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {
                                AppLogger.d("AndroidSystemAsrEngine", "onReadyForSpeech ($languageTag)")
                                val current = accumulatedText.toString().trim()
                                if (current.isNotBlank()) {
                                    trySend(AsrPartialResult(current, isFinal = false))
                                }
                            }
                            override fun onBeginningOfSpeech() {
                                AppLogger.d("AndroidSystemAsrEngine", "onBeginningOfSpeech ($languageTag)")
                                val current = accumulatedText.toString().trim()
                                if (current.isNotBlank()) {
                                    trySend(AsrPartialResult(current, isFinal = false))
                                }
                            }
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {
                                AppLogger.d("AndroidSystemAsrEngine", "onEndOfSpeech ($languageTag)")
                            }
                            override fun onError(error: Int) {
                                AppLogger.w("AndroidSystemAsrEngine", "SpeechRecognizer onError: код $error для $languageTag (triedFallback=$triedFallback, isPushToTalk=$isPushToTalk, isReleased=$isReleased)")

                                if (this@AndroidSystemAsrEngine.isPushToTalk && !this@AndroidSystemAsrEngine.isReleased) {
                                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == 10 || error == 8) {
                                        AppLogger.i("AndroidSystemAsrEngine", "PushToTalk: перезапуск слушающего сервиса после ошибки $error...")
                                        startListeningWithRecognizer(useOnDevice = false, preferOffline = false)
                                        return
                                    }
                                }

                                if ((error == 10 || error == 12 || error == 13 || error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_SERVER || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) && !triedFallback) {
                                    triedFallback = true
                                    AppLogger.i("AndroidSystemAsrEngine", "Активация fallback режима без офлайна для $languageTag (ошибка $error)")
                                    startListeningWithRecognizer(useOnDevice = false, preferOffline = false)
                                    return
                                }

                                val errorMsg = when (error) {
                                    SpeechRecognizer.ERROR_NO_MATCH -> "Речь не распознана на языке $languageTag. Повторите попытку."
                                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Время ожидания речи истекло"
                                    SpeechRecognizer.ERROR_AUDIO -> "Ошибка аудиозаписи микрофона"
                                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет разрешения на запись аудио"
                                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Служба распознавания речи занята. Повторите попытку."
                                    10 -> "Служба распознавания перезапущена. Попробуйте снова."
                                    else -> "Ошибка распознавания речи (код $error)"
                                }
                                trySend(AsrPartialResult(errorMsg, isFinal = true, confidence = 0.0f))
                                close()
                            }

                            override fun onResults(results: Bundle?) {
                                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                AppLogger.i("AndroidSystemAsrEngine", "onResults ($languageTag): ${matches?.joinToString(", ")}")
                                val recognizedText = matches?.firstOrNull { it.isNotBlank() } ?: ""

                                if (this@AndroidSystemAsrEngine.isPushToTalk && !this@AndroidSystemAsrEngine.isReleased) {
                                    if (recognizedText.isNotBlank()) {
                                        if (accumulatedText.isNotEmpty()) accumulatedText.append(" ")
                                        accumulatedText.append(recognizedText)
                                    }
                                    val currentTotal = accumulatedText.toString().trim()
                                    AppLogger.i("AndroidSystemAsrEngine", "PushToTalk: промежуточная фраза накоплена '$currentTotal', продолжается удержание кнопки...")
                                    trySend(AsrPartialResult(currentTotal, isFinal = false))
                                    startListeningWithRecognizer(useOnDevice = true, preferOffline = true)
                                } else {
                                    val finalText = if (this@AndroidSystemAsrEngine.isPushToTalk) {
                                        if (recognizedText.isNotBlank()) {
                                            if (accumulatedText.isNotEmpty()) accumulatedText.append(" ")
                                            accumulatedText.append(recognizedText)
                                        }
                                        accumulatedText.toString().trim()
                                    } else {
                                        recognizedText.trim()
                                    }

                                    if (finalText.isNotBlank()) {
                                        trySend(AsrPartialResult(finalText, isFinal = true, confidence = 0.95f))
                                    } else {
                                        trySend(AsrPartialResult("Речь не распознана. Повторите попытку.", isFinal = true, confidence = 0.0f))
                                    }
                                    close()
                                }
                            }

                            override fun onPartialResults(partialResults: Bundle?) {
                                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                val text = matches?.firstOrNull { it.isNotBlank() }
                                if (!text.isNullOrBlank()) {
                                    val combined = if (accumulatedText.isNotEmpty()) {
                                        "${accumulatedText.toString().trim()} $text"
                                    } else text
                                    AppLogger.d("AndroidSystemAsrEngine", "onPartialResults ($languageTag): $combined")
                                    trySend(AsrPartialResult(combined, isFinal = false))
                                }
                            }

                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        }

                        recognizer.setRecognitionListener(listener)
                        recognizer.startListening(createIntent(preferOffline))
                    } catch (e: Exception) {
                        AppLogger.e("AndroidSystemAsrEngine", "Исключение при старте прослушивания: ${e.message}", e)
                        if (!triedFallback) {
                            triedFallback = true
                            startListeningWithRecognizer(useOnDevice = false, preferOffline = false)
                        } else {
                            trySend(AsrPartialResult("Ошибка запуска распознавателя: ${e.message}", isFinal = true, confidence = 0.0f))
                            close()
                        }
                    }
                }, 200)
            }
        }

        startListeningWithRecognizer(useOnDevice = true, preferOffline = true)

        awaitClose {
            mainHandler.post {
                try {
                    speechRecognizer?.stopListening()
                    speechRecognizer?.destroy()
                } catch (_: Exception) {}
                speechRecognizer = null
            }
        }
    }

    override suspend fun stop() {
        isReleased = true
        withContext(Dispatchers.Main) {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {}
        }
    }

    override fun release() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {}
            speechRecognizer = null
        }
    }
}

class RussianAsrEngine(
    private val modelRepository: ModelRepository,
    private val systemAsrEngine: AndroidSystemAsrEngine? = null
) : AsrEngine {
    override val id: String = "asr-ru-sherpa"
    override val language: Language = Language.RUSSIAN

    override suspend fun prepare(): Result<Unit> {
        val model = modelRepository.getInstalledModel(id)
        if (model != null && model.state == "INSTALLED") {
            return Result.success(Unit)
        }
        return systemAsrEngine?.prepare()
            ?: Result.failure(ModelNotInstalledException("Локальная ASR модель ($id) не установлена и системный распознаватель недоступен"))
    }

    override fun recognize(audioFrames: Flow<ByteArray>, isPushToTalk: Boolean): Flow<AsrPartialResult> {
        val sysEngine = systemAsrEngine
        if (sysEngine != null) {
            return sysEngine.recognize(audioFrames, isPushToTalk)
        }
        return flow {
            var frameCount = 0
            var maxVolume = 0f
            audioFrames.collect { frame ->
                frameCount++
                val volume = calculateRmsVolume(frame)
                if (volume > maxVolume) maxVolume = volume

                if (frameCount % 5 == 0) {
                    emit(AsrPartialResult(text = "Анализ аудиосигнала PCM ru-RU (${volume.toInt()} dB)...", isFinal = false))
                }
                if (frameCount >= 15) {
                    emit(AsrPartialResult(text = "Речь не распознана. Требуется локальная ASR модель (ru-RU).", isFinal = true, confidence = 0.0f))
                    return@collect
                }
            }
        }
    }

    private fun calculateRmsVolume(buffer: ByteArray): Float {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i < buffer.size - 1) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val shortSample = sample.toShort()
            sum += shortSample * shortSample
            count++
            i += 2
        }
        if (count == 0) return 0f
        return Math.sqrt(sum / count).toFloat()
    }

    override suspend fun stop() {
        systemAsrEngine?.stop()
    }

    override fun release() {
        systemAsrEngine?.release()
    }
}

class ChineseAsrEngine(
    private val modelRepository: ModelRepository,
    private val systemAsrEngine: AndroidSystemAsrEngine? = null
) : AsrEngine {
    override val id: String = "asr-zh-sherpa"
    override val language: Language = Language.CHINESE_SIMPLIFIED

    override suspend fun prepare(): Result<Unit> {
        val model = modelRepository.getInstalledModel(id)
        if (model != null && model.state == "INSTALLED") {
            return Result.success(Unit)
        }
        return systemAsrEngine?.prepare()
            ?: Result.failure(ModelNotInstalledException("Локальная ASR модель ($id) не установлена и системный распознаватель недоступен"))
    }

    override fun recognize(audioFrames: Flow<ByteArray>, isPushToTalk: Boolean): Flow<AsrPartialResult> {
        val sysEngine = systemAsrEngine
        if (sysEngine != null) {
            return sysEngine.recognize(audioFrames, isPushToTalk)
        }
        return flow {
            var frameCount = 0
            var maxVolume = 0f
            audioFrames.collect { frame ->
                frameCount++
                val volume = calculateRmsVolume(frame)
                if (volume > maxVolume) maxVolume = volume

                if (frameCount % 5 == 0) {
                    emit(AsrPartialResult(text = "中文语音信号分析 zh-CN (${volume.toInt()} dB)...", isFinal = false))
                }
                if (frameCount >= 15) {
                    emit(AsrPartialResult(text = "Речь не распознана. Требуется локальная ASR модель (zh-CN).", isFinal = true, confidence = 0.0f))
                    return@collect
                }
            }
        }
    }

    private fun calculateRmsVolume(buffer: ByteArray): Float {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i < buffer.size - 1) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val shortSample = sample.toShort()
            sum += shortSample * shortSample
            count++
            i += 2
        }
        if (count == 0) return 0f
        return Math.sqrt(sum / count).toFloat()
    }

    override suspend fun stop() {
        systemAsrEngine?.stop()
    }

    override fun release() {
        systemAsrEngine?.release()
    }
}

class AsrRouter(
    private val russianAsrEngine: RussianAsrEngine,
    private val chineseAsrEngine: ChineseAsrEngine
) {
    fun getEngine(language: Language): AsrEngine {
        return when (language) {
            Language.CHINESE_SIMPLIFIED, Language.CHINESE_TRADITIONAL -> chineseAsrEngine
            else -> russianAsrEngine
        }
    }
}
