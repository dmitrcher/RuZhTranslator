package com.example.ruzhtranslator.feature.voice

import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.asr.AsrRouter
import com.example.ruzhtranslator.engine.asr.AudioCaptureManager
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.tts.PcmAudioPlayer
import com.example.ruzhtranslator.engine.tts.TtsRouter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.util.UUID

class VoiceTranslationCoordinator(
    private val asrRouter: AsrRouter,
    private val translationRouter: TranslationRouter,
    private val ttsRouter: TtsRouter,
    private val audioCaptureManager: AudioCaptureManager
) {
    private val _state = MutableStateFlow<ConversationState>(ConversationState.Idle)
    val state: StateFlow<ConversationState> = _state.asStateFlow()

    private val _utterances = MutableStateFlow<List<DialogueUtterance>>(emptyList())
    val utterances: StateFlow<List<DialogueUtterance>> = _utterances.asStateFlow()

    private val pcmAudioPlayer = PcmAudioPlayer()
    private var recordingJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun startListening(sourceLang: Language) {
        stopAll()
        _state.value = ConversationState.Listening(sourceLang)

        recordingJob = scope.launch(Dispatchers.IO) {
            try {
                val engine = asrRouter.getEngine(sourceLang)
                val prepareRes = engine.prepare()
                if (prepareRes.isFailure) {
                    _state.value = ConversationState.Error(prepareRes.exceptionOrNull()?.message ?: "ASR engine not ready")
                    return@launch
                }

                val audioFlow = emptyFlow<ByteArray>()
                engine.recognize(audioFlow).collect { partialResult ->
                    if (partialResult.isFinal) {
                        val conf = partialResult.confidence ?: 0.0f
                        if (conf <= 0.0f || partialResult.text.contains("не распознана") || partialResult.text.contains("не обнаруж")) {
                            _state.value = ConversationState.Error(partialResult.text)
                        } else {
                            onSpeechRecognized(partialResult.text, sourceLang)
                        }
                    } else {
                        _state.value = ConversationState.Recognizing(sourceLang)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) return@launch
                _state.value = ConversationState.Error(e.message ?: "Speech recognition error")
            }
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
            val req = TranslationRequest(text, sourceLang, targetLang)
            val res = translationRouter.translate(req)

            val utterance = DialogueUtterance(
                id = UUID.randomUUID().toString(),
                speakerLanguage = sourceLang,
                originalText = text,
                translatedText = res.translatedText
            )
            _utterances.value = _utterances.value + utterance

            speakText(res.translatedText, targetLang)
        } catch (e: Exception) {
            if (e is CancellationException) return
            _state.value = ConversationState.Error(e.message ?: "Translation error")
        }
    }

    suspend fun speakText(text: String, language: Language) {
        _state.value = ConversationState.Speaking(text)
        try {
            val ttsEngine = ttsRouter.getEngine(language)
            val ttsReq = TtsRequest(text, language)
            val chunks = ttsEngine.synthesize(ttsReq)
            pcmAudioPlayer.playChunks(chunks)
        } catch (e: Exception) {
            if (e is CancellationException) return
        } finally {
            _state.value = ConversationState.Idle
        }
    }

    fun stopAll() {
        recordingJob?.cancel()
        recordingJob = null
        audioCaptureManager.stopCapture()
        pcmAudioPlayer.stop()
        _state.value = ConversationState.Idle
    }

    fun clearUtterances() {
        _utterances.value = emptyList()
    }
}
