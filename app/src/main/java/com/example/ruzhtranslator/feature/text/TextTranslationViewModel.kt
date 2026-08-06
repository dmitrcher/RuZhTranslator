package com.example.ruzhtranslator.feature.text

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.asr.AsrEngine
import com.example.ruzhtranslator.engine.asr.AsrRouter
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import com.example.ruzhtranslator.engine.tts.TtsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

data class TextTranslationUiState(
    val sourceLanguage: Language = Language.RUSSIAN,
    val targetLanguage: Language = Language.CHINESE_SIMPLIFIED,
    val sourceText: String = "",
    val translatedText: String = "",
    val isTranslating: Boolean = false,
    val isSpeaking: Boolean = false,
    val isListening: Boolean = false,
    val isRecognizing: Boolean = false,
    val isPushToTalk: Boolean = false,
    val engineName: String = "",
    val isOffline: Boolean = true,
    val errorMessage: String? = null,
    val diagnostics: TranslationDiagnostics? = null
)

@HiltViewModel
class TextTranslationViewModel @Inject constructor(
    private val translationRouter: TranslationRouter,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: TranslationHistoryRepository,
    private val ttsCoordinator: TtsCoordinator,
    private val asrRouter: AsrRouter? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextTranslationUiState())
    val uiState: StateFlow<TextTranslationUiState> = _uiState.asStateFlow()

    private var asrJob: Job? = null
    private var activeAsrEngine: AsrEngine? = null

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _uiState.value = _uiState.value.copy(
                    sourceLanguage = settings.sourceLanguage,
                    targetLanguage = settings.targetLanguage
                )
            }
        }

        viewModelScope.launch {
            ttsCoordinator.state.collect { ttsState ->
                val isSpeaking = ttsState is TtsState.Initializing ||
                        ttsState is TtsState.Synthesizing ||
                        ttsState is TtsState.Playing
                val err = if (ttsState is TtsState.Error) ttsState.message else null
                _uiState.value = _uiState.value.copy(
                    isSpeaking = isSpeaking,
                    errorMessage = err ?: _uiState.value.errorMessage
                )
            }
        }
    }

    fun onSourceTextChange(text: String) {
        _uiState.value = _uiState.value.copy(sourceText = text, errorMessage = null)
    }

    fun swapLanguages() {
        viewModelScope.launch {
            settingsRepository.swapLanguages()
            val current = _uiState.value
            _uiState.value = current.copy(
                sourceLanguage = current.targetLanguage,
                targetLanguage = current.sourceLanguage,
                sourceText = current.translatedText,
                translatedText = current.sourceText,
                diagnostics = null
            )
        }
    }

    fun setSourceLanguage(lang: Language) {
        val targetLang = if (_uiState.value.targetLanguage == lang) {
            if (lang == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN
        } else {
            _uiState.value.targetLanguage
        }
        viewModelScope.launch {
            settingsRepository.updateLanguages(lang, targetLang)
            _uiState.value = _uiState.value.copy(sourceLanguage = lang, targetLanguage = targetLang)
        }
    }

    fun setTargetLanguage(lang: Language) {
        val sourceLang = if (_uiState.value.sourceLanguage == lang) {
            if (lang == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN
        } else {
            _uiState.value.sourceLanguage
        }
        viewModelScope.launch {
            settingsRepository.updateLanguages(sourceLang, lang)
            _uiState.value = _uiState.value.copy(sourceLanguage = sourceLang, targetLanguage = lang)
        }
    }

    fun startListening(isPushToTalk: Boolean = false) {
        val asr = asrRouter ?: return
        val sourceLang = _uiState.value.sourceLanguage
        stopListening()
        _uiState.value = _uiState.value.copy(isListening = true, isRecognizing = false, isPushToTalk = isPushToTalk, errorMessage = null)

        asrJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val engine = asr.getEngine(sourceLang)
                activeAsrEngine = engine
                val prepareRes = engine.prepare()
                if (prepareRes.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        isListening = false,
                        isRecognizing = false,
                        isPushToTalk = false,
                        errorMessage = prepareRes.exceptionOrNull()?.message ?: "ASR engine not ready"
                    )
                    return@launch
                }

                val audioFlow = emptyFlow<ByteArray>()
                engine.recognize(audioFlow, isPushToTalk = isPushToTalk).collect { partialResult ->
                    if (partialResult.isFinal) {
                        _uiState.value = _uiState.value.copy(isListening = false, isRecognizing = false, isPushToTalk = false)
                        val text = partialResult.text.trim()
                        val conf = partialResult.confidence ?: 0.0f
                        if (conf <= 0.0f || text.contains("не распознана") || text.contains("не обнаруж")) {
                            _uiState.value = _uiState.value.copy(errorMessage = text)
                        } else if (text.isNotBlank()) {
                            onSpeechRecognized(text, sourceLang)
                        }
                    } else {
                        _uiState.value = _uiState.value.copy(isRecognizing = true)
                    }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isListening = false,
                    isRecognizing = false,
                    isPushToTalk = false,
                    errorMessage = e.message ?: "Speech recognition error"
                )
            }
        }
    }

    fun stopListeningAndProcess() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                activeAsrEngine?.stop()
            } catch (_: Exception) {}
        }
    }

    fun onSpeechRecognized(recognizedText: String, sourceLang: Language) {
        if (recognizedText.isBlank()) return
        val detected = com.example.ruzhtranslator.core.util.LanguageDetector.detectLanguage(recognizedText) ?: sourceLang
        val targetLang = if (detected == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN
        viewModelScope.launch {
            settingsRepository.updateLanguages(detected, targetLang)
        }
        _uiState.value = _uiState.value.copy(
            sourceLanguage = detected,
            targetLanguage = targetLang,
            sourceText = recognizedText,
            errorMessage = null
        )
        translate()
    }

    fun stopListening() {
        asrJob?.cancel()
        asrJob = null
        activeAsrEngine = null
        _uiState.value = _uiState.value.copy(isListening = false, isRecognizing = false, isPushToTalk = false)
    }

    fun translate() {
        val text = _uiState.value.sourceText.trim()
        if (text.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Введите текст для перевода", diagnostics = null)
            return
        }

        // Auto-detect script to ensure source/target languages match the input text
        val detectedSource = com.example.ruzhtranslator.core.util.LanguageDetector.detectLanguage(text)
        val actualSource = detectedSource ?: _uiState.value.sourceLanguage
        val actualTarget = if (actualSource == _uiState.value.targetLanguage) {
            if (actualSource == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN
        } else {
            _uiState.value.targetLanguage
        }

        _uiState.value = _uiState.value.copy(
            sourceLanguage = actualSource,
            targetLanguage = actualTarget
        )

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isTranslating = true, errorMessage = null)
            try {
                val settings = settingsRepository.settingsFlow.first()
                val req = TranslationRequest(
                    text = text,
                    sourceLanguage = actualSource,
                    targetLanguage = actualTarget,
                    mode = settings.engineMode
                )
                val result = translationRouter.translate(req)
                when (result) {
                    is TranslationResult.Success -> {
                        _uiState.value = _uiState.value.copy(
                            translatedText = result.translatedText,
                            engineName = result.engineId,
                            isOffline = result.isOffline,
                            isTranslating = false,
                            errorMessage = null,
                            diagnostics = result.diagnostics
                        )
                        if (settings.saveHistoryEnabled && result.translatedText.isNotEmpty()) {
                            historyRepository.saveTranslation(text, req.sourceLanguage, req.targetLanguage, result)
                        }
                    }
                    is TranslationResult.Failure -> {
                        _uiState.value = _uiState.value.copy(
                            translatedText = "",
                            engineName = result.engineId,
                            isOffline = result.isOffline,
                            isTranslating = false,
                            errorMessage = result.userMessage,
                            diagnostics = result.diagnostics
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    errorMessage = e.message ?: "Ошибка перевода",
                    diagnostics = null
                )
            }
        }
    }

    fun speakTranslation() {
        val text = _uiState.value.translatedText.trim()
        if (text.isBlank()) return
        val targetLang = _uiState.value.targetLanguage
        ttsCoordinator.speakTranslatedText(text, targetLang)
    }

    fun stopSpeaking() {
        ttsCoordinator.stop()
    }

    fun clearText() {
        stopListening()
        ttsCoordinator.stop()
        _uiState.value = _uiState.value.copy(sourceText = "", translatedText = "", errorMessage = null, diagnostics = null, isSpeaking = false)
    }

    override fun onCleared() {
        super.onCleared()
        stopListening()
        ttsCoordinator.stop()
    }

    class Factory(
        private val translationRouter: TranslationRouter,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: TranslationHistoryRepository,
        private val ttsCoordinator: TtsCoordinator,
        private val asrRouter: AsrRouter? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TextTranslationViewModel(translationRouter, settingsRepository, historyRepository, ttsCoordinator, asrRouter) as T
        }
    }
}
