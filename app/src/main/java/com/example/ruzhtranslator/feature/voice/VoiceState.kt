package com.example.ruzhtranslator.feature.voice

import com.example.ruzhtranslator.core.model.Language

sealed interface VoiceState {
    data object Idle : VoiceState
    data class Listening(val language: Language, val isPushToTalk: Boolean) : VoiceState
    data class EndpointDetected(val durationMs: Long) : VoiceState
    data class Recognizing(val language: Language, val partialText: String) : VoiceState
    data class Translating(val sourceText: String) : VoiceState
    data class Speaking(val text: String, val language: Language) : VoiceState
    data object Interrupted : VoiceState
    data class Failed(val userMessage: String) : VoiceState
}
