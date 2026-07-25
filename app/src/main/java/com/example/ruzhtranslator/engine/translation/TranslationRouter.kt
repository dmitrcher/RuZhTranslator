package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.core.model.TranslationResult
import com.example.ruzhtranslator.core.settings.SettingsRepository
import kotlinx.coroutines.flow.first

class TranslationRouter(
    private val localEngine: LocalTranslationEngine,
    private val onlineEngine: OpenAiCompatibleTranslationEngine,
    private val settingsRepository: SettingsRepository
) {

    fun getActiveEngineId(): String = "router-active"

    suspend fun translate(request: TranslationRequest): TranslationResult {
        val settings = settingsRepository.settingsFlow.first()
        val mode = request.mode

        if (settings.privacyModeEnabled) {
            return localEngine.translate(request)
        }

        return when (mode) {
            EngineMode.LOCAL_ONLY -> {
                localEngine.translate(request)
            }
            EngineMode.ONLINE_ONLY -> {
                if (!settings.cloudAllowed) {
                    throw PrivacyModeException("Использование облака отключено в настройках.")
                }
                onlineEngine.translate(request)
            }
            EngineMode.AUTO -> {
                try {
                    localEngine.translate(request)
                } catch (e: ModelNotInstalledException) {
                    if (settings.cloudAllowed && settings.hasApiKey) {
                        onlineEngine.translate(request)
                    } else {
                        throw e
                    }
                }
            }
        }
    }
}
