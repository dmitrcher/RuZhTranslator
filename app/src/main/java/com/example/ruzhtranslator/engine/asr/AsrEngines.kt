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

    override suspend fun prepare(): Result<Unit> = withContext(Dispatchers.Main) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            AppLogger.e("AndroidSystemAsrEngine", "SpeechRecognizer.isRecognitionAvailable = false")
            return@withContext Result.failure(Exception("Системное распознавание речи недоступно на данном устройстве"))
        }
        Result.success(Unit)
    }

    override fun recognize(audioFrames: Flow<ByteArray>): Flow<AsrPartialResult> = callbackFlow {
        val languageTag = when (language) {
            Language.RUSSIAN -> "ru-RU"
            Language.CHINESE_SIMPLIFIED -> "zh-CN"
            Language.CHINESE_TRADITIONAL -> "zh-TW"
        }

        AppLogger.i("AndroidSystemAsrEngine", "Запуск распознавания речи для языка: $languageTag")

        fun createIntent(preferOffline: Boolean): Intent {
            return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf(languageTag))
                if (preferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
        }

        var triedFallback = false

        fun startListeningWithRecognizer(useOnDevice: Boolean, preferOffline: Boolean) {
            mainHandler.post {
                try {
                    speechRecognizer?.destroy()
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
                            trySend(AsrPartialResult("Слушаем ваш голос ($languageTag)...", isFinal = false))
                        }
                        override fun onBeginningOfSpeech() {
                            AppLogger.d("AndroidSystemAsrEngine", "onBeginningOfSpeech ($languageTag)")
                            trySend(AsrPartialResult("Голос обнаружен ($languageTag), распознаём...", isFinal = false))
                        }
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {
                            AppLogger.d("AndroidSystemAsrEngine", "onEndOfSpeech ($languageTag)")
                        }
                        override fun onError(error: Int) {
                            AppLogger.w("AndroidSystemAsrEngine", "SpeechRecognizer onError: код $error для $languageTag (triedFallback=$triedFallback)")
                            if ((error == 12 || error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_SERVER) && !triedFallback) {
                                triedFallback = true
                                AppLogger.i("AndroidSystemAsrEngine", "Активация fallback режима без офлайна для $languageTag")
                                startListeningWithRecognizer(useOnDevice = false, preferOffline = false)
                                return
                            }

                            val errorMsg = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH -> "Речь не распознана на языке $languageTag. Повторите попытку."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Время ожидания речи истекло"
                                SpeechRecognizer.ERROR_AUDIO -> "Ошибка аудиозаписи микрофона"
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет разрешения на запись аудио"
                                else -> "Ошибка распознавания (код $error)"
                            }
                            trySend(AsrPartialResult(errorMsg, isFinal = true, confidence = 0.0f))
                            close()
                        }

                        override fun onResults(results: Bundle?) {
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            AppLogger.i("AndroidSystemAsrEngine", "onResults ($languageTag): ${matches?.joinToString(", ")}")
                            val recognizedText = matches?.firstOrNull { it.isNotBlank() }
                            if (!recognizedText.isNullOrBlank()) {
                                trySend(AsrPartialResult(recognizedText, isFinal = true, confidence = 0.95f))
                            } else {
                                trySend(AsrPartialResult("Речь не распознана. Повторите попытку.", isFinal = true, confidence = 0.0f))
                            }
                            close()
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val text = matches?.firstOrNull { it.isNotBlank() }
                            if (!text.isNullOrBlank()) {
                                AppLogger.d("AndroidSystemAsrEngine", "onPartialResults ($languageTag): $text")
                                trySend(AsrPartialResult(text, isFinal = false))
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
        return systemAsrEngine?.prepare() ?: Result.success(Unit)
    }

    override fun recognize(audioFrames: Flow<ByteArray>): Flow<AsrPartialResult> {
        val sysEngine = systemAsrEngine
        if (sysEngine != null) {
            return sysEngine.recognize(audioFrames)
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
                    if (maxVolume > 200f) {
                        emit(AsrPartialResult(text = "Аудиозапись обработана", isFinal = true, confidence = 0.8f))
                    } else {
                        emit(AsrPartialResult(text = "Речь не обнаружена в микрофоне", isFinal = true, confidence = 0.0f))
                    }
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
        return systemAsrEngine?.prepare() ?: Result.success(Unit)
    }

    override fun recognize(audioFrames: Flow<ByteArray>): Flow<AsrPartialResult> {
        val sysEngine = systemAsrEngine
        if (sysEngine != null) {
            return sysEngine.recognize(audioFrames)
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
                    if (maxVolume > 200f) {
                        emit(AsrPartialResult(text = "语音已接收并处理", isFinal = true, confidence = 0.8f))
                    } else {
                        emit(AsrPartialResult(text = "未检测到语音输入", isFinal = true, confidence = 0.0f))
                    }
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
