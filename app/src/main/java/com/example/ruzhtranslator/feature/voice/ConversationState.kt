package com.example.ruzhtranslator.feature.voice

import com.example.ruzhtranslator.core.model.Language

sealed interface ConversationState {
    data object Idle : ConversationState
    data class Listening(val language: Language, val isPushToTalk: Boolean = false) : ConversationState
    data class Recognizing(val language: Language, val isPushToTalk: Boolean = false) : ConversationState
    data class Translating(val sourceText: String) : ConversationState
    data class Speaking(val translatedText: String) : ConversationState
    data class Error(val message: String) : ConversationState
}

data class DialogueUtterance(
    val id: String,
    val speakerLanguage: Language,
    val originalText: String,
    val translatedText: String,
    val timestamp: Long = System.currentTimeMillis()
)
