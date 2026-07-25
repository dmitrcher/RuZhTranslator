package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.EngineTestResult
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.core.model.TranslationResult

interface TranslationEngine {
    val id: String
    val displayName: String
    val isOffline: Boolean

    fun supports(
        sourceLanguage: Language,
        targetLanguage: Language
    ): Boolean

    suspend fun translate(
        request: TranslationRequest
    ): TranslationResult

    suspend fun testConnection(): EngineTestResult
}

class ModelNotInstalledException(message: String) : Exception(message)
class ApiKeyMissingException(message: String) : Exception(message)
class PrivacyModeException(message: String) : Exception(message)
