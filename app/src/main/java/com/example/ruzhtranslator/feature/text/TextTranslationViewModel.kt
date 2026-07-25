package com.example.ruzhtranslator.feature.text

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.tts.TtsRouter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class TextTranslationUiState(
    val sourceLanguage: Language = Language.RUSSIAN,
    val targetLanguage: Language = Language.CHINESE_SIMPLIFIED,
    val sourceText: String = "",
    val translatedText: String = "",
    val isTranslating: Boolean = false,
    val engineName: String = "",
    val isOffline: Boolean = true,
    val errorMessage: String? = null
)

class TextTranslationViewModel(
    private val translationRouter: TranslationRouter,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: TranslationHistoryRepository,
    private val ttsRouter: TtsRouter
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextTranslationUiState())
    val uiState: StateFlow<TextTranslationUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _uiState.value = _uiState.value.copy(
                    sourceLanguage = settings.sourceLanguage,
                    targetLanguage = settings.targetLanguage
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
                translatedText = current.sourceText
            )
        }
    }

    fun setSourceLanguage(lang: Language) {
        viewModelScope.launch {
            settingsRepository.updateSourceLanguage(lang)
            _uiState.value = _uiState.value.copy(sourceLanguage = lang)
        }
    }

    fun setTargetLanguage(lang: Language) {
        viewModelScope.launch {
            settingsRepository.updateTargetLanguage(lang)
            _uiState.value = _uiState.value.copy(targetLanguage = lang)
        }
    }

    fun translate() {
        val text = _uiState.value.sourceText.trim()
        if (text.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Введите текст для перевода")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isTranslating = true, errorMessage = null)
            try {
                val settings = settingsRepository.settingsFlow.first()
                val req = TranslationRequest(
                    text = text,
                    sourceLanguage = _uiState.value.sourceLanguage,
                    targetLanguage = _uiState.value.targetLanguage,
                    mode = settings.engineMode
                )
                val result = translationRouter.translate(req)
                _uiState.value = _uiState.value.copy(
                    translatedText = result.translatedText,
                    engineName = result.engineId,
                    isOffline = result.isOffline,
                    isTranslating = false
                )
                if (settings.saveHistoryEnabled) {
                    historyRepository.saveTranslation(text, req.sourceLanguage, req.targetLanguage, result)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    errorMessage = e.message ?: "Ошибка перевода"
                )
            }
        }
    }

    fun clearText() {
        _uiState.value = _uiState.value.copy(sourceText = "", translatedText = "", errorMessage = null)
    }

    class Factory(
        private val translationRouter: TranslationRouter,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: TranslationHistoryRepository,
        private val ttsRouter: TtsRouter
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TextTranslationViewModel(translationRouter, settingsRepository, historyRepository, ttsRouter) as T
        }
    }
}
