package com.example.ruzhtranslator.engine.tts

import android.content.Context
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface TtsState {
    object Idle : TtsState
    data class Initializing(val backendLabel: String) : TtsState
    data class Synthesizing(val backendLabel: String) : TtsState
    data class Playing(val backendLabel: String) : TtsState
    object Stopped : TtsState
    data class Error(val message: String) : TtsState
}

open class TtsCoordinator(
    val context: Context?,
    private val _log: DiagnosticLog?,
    private val _modelManager: ModelManager?,
    private val _piperBackend: PiperTtsBackend?,
    private val _meloBackend: MeloTtsBackend?,
    private val _audioPlayer: AudioPlayer?
) {
    val log: DiagnosticLog? get() = _log
    val modelManager: ModelManager? get() = _modelManager
    val piperBackend: PiperTtsBackend? get() = _piperBackend
    val meloBackend: MeloTtsBackend? get() = _meloBackend
    val audioPlayer: AudioPlayer? get() = _audioPlayer

    constructor(context: Context) : this(
        context,
        DiagnosticLog(context),
        ModelManager(context, DiagnosticLog(context)),
        PiperTtsBackend(context, ModelManager(context, DiagnosticLog(context)), DiagnosticLog(context)),
        MeloTtsBackend(context, ModelManager(context, DiagnosticLog(context)), DiagnosticLog(context)),
        AudioPlayer(context, DiagnosticLog(context))
    )

    constructor() : this(null, null, null, null, null, null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val executionMutex = Mutex()
    private var currentJob: Job? = null

    private val _state = MutableStateFlow<TtsState>(TtsState.Idle)
    open val state: StateFlow<TtsState> = _state.asStateFlow()

    open fun speakTranslatedText(text: String, language: Language) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            AppLogger.w(TAG, "Ignore TTS request for empty string")
            return
        }

        stopCurrentWork()

        currentJob = scope.launch {
            executionMutex.withLock {
                val backendLabel = if (isChinese(language)) "Melo" else "Piper"
                val backend = if (isChinese(language)) meloBackend else piperBackend
                val player = audioPlayer

                if (backend == null || player == null) {
                    _state.value = TtsState.Error("TTS backend is not available")
                    return@launch
                }

                try {
                    _state.value = TtsState.Initializing(backendLabel)
                    AppLogger.i(TAG, "[$backendLabel] Initializing local ONNX TTS engine for language=$language")
                    backend.initialize()

                    _state.value = TtsState.Synthesizing(backendLabel)
                    AppLogger.i(TAG, "[$backendLabel] Synthesizing speech for text length=${trimmed.length}")

                    val chunks = splitIntoChunks(trimmed)
                    val combinedSamples = mutableListOf<Float>()
                    var targetSampleRate = 22050

                    for (chunk in chunks) {
                        if (chunk.isBlank()) continue
                        val chunkAudio = backend.synthesize(chunk)
                        if (chunkAudio.sampleRate > 0) {
                            targetSampleRate = chunkAudio.sampleRate
                        }
                        chunkAudio.samples.forEach { combinedSamples.add(it) }
                    }

                    if (combinedSamples.isEmpty()) {
                        _state.value = TtsState.Error("Synthesized PCM is empty")
                        return@launch
                    }

                    val finalAudio = GeneratedAudio(combinedSamples.toFloatArray(), targetSampleRate)
                    _state.value = TtsState.Playing(backendLabel)
                    AppLogger.i(TAG, "[$backendLabel] Playing audio via AudioTrack: ${finalAudio.samples.size} samples @ ${finalAudio.sampleRate}Hz")
                    player.play(finalAudio, backendLabel)

                    _state.value = TtsState.Idle
                    AppLogger.i(TAG, "[$backendLabel] Playback completed successfully")
                } catch (e: CancellationException) {
                    _state.value = TtsState.Stopped
                    AppLogger.i(TAG, "[$backendLabel] Speech synthesis or playback was stopped")
                } catch (e: Throwable) {
                    val rawMsg = e.message ?: "Неизвестная ошибка синтеза речи"
                    val userMsg = when {
                        rawMsg.contains("Audio validation failed") || rawMsg.contains("PCM is empty") ->
                            "Ошибка озвучивания: оффлайн-модель синтеза речи недоступна или вернула пустой аудиопоток"
                        rawMsg.contains("TTS backend is not available") ->
                            "Ошибка озвучивания: движок синтеза речи недоступен"
                        else -> rawMsg
                    }
                    _state.value = TtsState.Error(userMsg)
                    AppLogger.e(TAG, "[$backendLabel] Speech synthesis failed", e)
                }
            }
        }
    }

    open fun stop() {
        stopCurrentWork()
        _state.value = TtsState.Stopped
    }

    private fun stopCurrentWork() {
        audioPlayer?.stop()
        piperBackend?.cancel()
        meloBackend?.cancel()
        currentJob?.cancel()
        currentJob = null
    }

    fun release() {
        stopCurrentWork()
        scope.launch(NonCancellable + Dispatchers.IO) {
            executionMutex.withLock {
                try {
                    audioPlayer?.release()
                    piperBackend?.release()
                    meloBackend?.release()
                    _state.value = TtsState.Idle
                    AppLogger.i(TAG, "TtsCoordinator fully released")
                } catch (e: Throwable) {
                    AppLogger.e(TAG, "Failed releasing TtsCoordinator", e)
                }
            }
        }
    }

    private fun isChinese(language: Language): Boolean {
        return language == Language.CHINESE_SIMPLIFIED || language == Language.CHINESE_TRADITIONAL
    }

    private fun splitIntoChunks(text: String): List<String> {
        val delimiters = charArrayOf('.', '!', '?', '；', '。', '！', '？', '\n')
        val result = mutableListOf<String>()
        var current = StringBuilder()

        for (ch in text) {
            current.append(ch)
            if (delimiters.contains(ch) || current.length >= 100) {
                val str = current.toString().trim()
                if (str.isNotEmpty()) {
                    result.add(str)
                }
                current = StringBuilder()
            }
        }

        val remaining = current.toString().trim()
        if (remaining.isNotEmpty()) {
            result.add(remaining)
        }

        return if (result.isEmpty()) listOf(text) else result
    }

    companion object {
        private const val TAG = "TtsCoordinator"
    }
}
