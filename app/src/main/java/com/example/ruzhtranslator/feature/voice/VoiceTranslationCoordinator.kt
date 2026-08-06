package com.example.ruzhtranslator.feature.voice

import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.asr.AsrRouter
import com.example.ruzhtranslator.engine.asr.AudioCaptureManager
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

class VoiceTranslationCoordinator(
    private val asrRouter: AsrRouter,
    private val translationRouter: TranslationRouter,
    private val ttsCoordinator: TtsCoordinator,
    private val audioCaptureManager: AudioCaptureManager,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: TranslationHistoryRepository? = null
) {
    private val _state = MutableStateFlow<ConversationState>(ConversationState.Idle)
    val state: StateFlow<ConversationState> = _state.asStateFlow()

    private val _utterances = MutableStateFlow<List<DialogueUtterance>>(emptyList())
    val utterances: StateFlow<List<DialogueUtterance>> = _utterances.asStateFlow()

    private var recordingJob: Job? = null
    private var activeAsrEngine: com.example.ruzhtranslator.engine.asr.AsrEngine? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun startListening(sourceLang: Language, isPushToTalk: Boolean = false) {
        stopAll()
        _state.value = ConversationState.Listening(sourceLang, isPushToTalk)

        recordingJob = scope.launch(Dispatchers.IO) {
            try {
                val engine = asrRouter.getEngine(sourceLang)
                activeAsrEngine = engine
                val prepareRes = engine.prepare()
                if (prepareRes.isFailure) {
                    _state.value = ConversationState.Error(prepareRes.exceptionOrNull()?.message ?: "ASR engine not ready")
                    return@launch
                }

                val audioFlow = emptyFlow<ByteArray>()
                engine.recognize(audioFlow, isPushToTalk = isPushToTalk).collect { partialResult ->
                    if (partialResult.isFinal) {
                        val conf = partialResult.confidence ?: 0.0f
                        if (conf <= 0.0f || partialResult.text.contains("не распознана") || partialResult.text.contains("не обнаруж")) {
                            _state.value = ConversationState.Error(partialResult.text)
                        } else {
                            onSpeechRecognized(partialResult.text, sourceLang)
                        }
                    } else {
                        _state.value = ConversationState.Recognizing(sourceLang, isPushToTalk)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) return@launch
                _state.value = ConversationState.Error(e.message ?: "Speech recognition error")
            }
        }
    }

    fun stopAndProcess() {
        scope.launch {
            try {
                activeAsrEngine?.stop()
            } catch (_: Exception) {}
        }
    }

    private suspend fun onSpeechRecognized(text: String, sourceLang: Language) {
        audioCaptureManager.stopCapture()
        if (text.isBlank()) {
            _state.value = ConversationState.Idle
            return
        }

        _state.value = ConversationState.Translating(text)
        val targetLang = if (sourceLang == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN

        try {
            val settings = settingsRepository.settingsFlow.first()
            val req = TranslationRequest(
                text = text,
                sourceLanguage = sourceLang,
                targetLanguage = targetLang,
                mode = settings.engineMode
            )
            val res = translationRouter.translate(req)

            when (res) {
                is TranslationResult.Success -> {
                    if (res.translatedText.isNotEmpty()) {
                        val utterance = DialogueUtterance(
                            id = UUID.randomUUID().toString(),
                            speakerLanguage = sourceLang,
                            originalText = text,
                            translatedText = res.translatedText
                        )
                        _utterances.value = _utterances.value + utterance
                        if (settings.saveHistoryEnabled) {
                            historyRepository?.saveTranslation(text, sourceLang, targetLang, res)
                        }
                        speakText(res.translatedText, targetLang)
                    } else {
                        _state.value = ConversationState.Idle
                    }
                }
                is TranslationResult.Failure -> {
                    _state.value = ConversationState.Error(res.userMessage)
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) return
            _state.value = ConversationState.Error(e.message ?: "Translation error")
        }
    }

    suspend fun speakText(text: String, language: Language) {
        if (text.isBlank()) return
        _state.value = ConversationState.Speaking(text)
        try {
            ttsCoordinator.speakTranslatedText(text, language)
        } catch (e: Exception) {
            if (e is CancellationException) return
            _state.value = ConversationState.Error(e.message ?: "TTS playback error")
            return
        } finally {
            if (_state.value is ConversationState.Speaking) {
                _state.value = ConversationState.Idle
            }
        }
    }

    fun stopAll() {
        recordingJob?.cancel()
        recordingJob = null
        activeAsrEngine = null
        audioCaptureManager.stopCapture()
        ttsCoordinator.stop()
        _state.value = ConversationState.Idle
    }

    fun clearUtterances() {
        _utterances.value = emptyList()
    }
}
