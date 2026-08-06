package com.example.ruzhtranslator.domain

import com.example.ruzhtranslator.core.model.EngineAvailability
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.LanguagePair
import com.example.ruzhtranslator.core.model.TranslationRequest

interface TranslationEngine {
    val id: String
    val displayName: String
    val isOffline: Boolean
    fun supports(sourceLanguage: Language, targetLanguage: Language): Boolean
    suspend fun checkAvailability(pair: LanguagePair): EngineAvailability
}

interface SpeechPlayer {
    suspend fun speak(text: String, language: Language): Result<Unit>
    suspend fun stop()
}

interface PcmAudioPlayer {
    suspend fun play(samples: ByteArray, sampleRate: Int)
    fun stop()
}

interface ScreenCaptureSession {
    fun isCapturing(): Boolean
    suspend fun stop()
}
