package com.example.ruzhtranslator.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ruzhtranslator.core.model.Language
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class DialogueTranslationViewModel @Inject constructor(
    val coordinator: VoiceTranslationCoordinator
) : ViewModel() {

    val state: StateFlow<ConversationState> = coordinator.state
    val utterances: StateFlow<List<DialogueUtterance>> = coordinator.utterances

    fun startListening(language: Language, isPushToTalk: Boolean = false) {
        coordinator.startListening(language, isPushToTalk)
    }

    fun stopAndProcess() {
        coordinator.stopAndProcess()
    }

    fun stop() {
        coordinator.stopAll()
    }

    fun replay(utterance: DialogueUtterance) {
        viewModelScope.launch {
            val targetLang = if (utterance.speakerLanguage == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN
            coordinator.speakText(utterance.translatedText, targetLang)
        }
    }

    fun clear() {
        coordinator.clearUtterances()
    }

    class Factory(
        private val coordinator: VoiceTranslationCoordinator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DialogueTranslationViewModel(coordinator) as T
        }
    }
}
