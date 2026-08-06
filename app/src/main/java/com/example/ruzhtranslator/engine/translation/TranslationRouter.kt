package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.*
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

        // Privacy Mode strictly forbids network requests
        if (settings.privacyModeEnabled) {
            if (mode == EngineMode.ONLINE_ONLY) {
                return TranslationResult.Failure(
                    error = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK,
                    userMessage = "Сетевой перевод заблокирован режимом приватности.",
                    engineId = onlineEngine.id,
                    isOffline = false,
                    latencyMs = 0,
                    diagnostics = TranslationDiagnostics(
                        requestedEngineMode = mode,
                        selectedBackend = TranslationBackend.NONE,
                        modelId = onlineEngine.id,
                        errorCode = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK.name
                    )
                )
            }
            return localEngine.translate(request)
        }

        return when (mode) {
            EngineMode.LOCAL_ONLY -> {
                localEngine.translate(request)
            }
            EngineMode.ONLINE_ONLY -> {
                if (!settings.cloudAllowed) {
                    return TranslationResult.Failure(
                        error = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK,
                        userMessage = "Использование облака отключено в настройках.",
                        engineId = "router-active",
                        isOffline = false,
                        latencyMs = 0,
                        diagnostics = TranslationDiagnostics(
                            requestedEngineMode = mode,
                            selectedBackend = TranslationBackend.NONE,
                            errorCode = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK.name
                        )
                    )
                }
                onlineEngine.translate(request)
            }
            EngineMode.AUTO -> {
                val localResult = localEngine.translate(request)
                if (localResult is TranslationResult.Success) {
                    return localResult
                }

                // Automatic cloud fallback if permitted by settings and privacy mode is disabled
                if (settings.cloudAllowed && !settings.privacyModeEnabled) {
                    val onlineResult = onlineEngine.translate(request)
                    if (onlineResult is TranslationResult.Success) {
                        val diag = onlineResult.diagnostics.copy(
                            fallbackUsed = true,
                            fallbackFrom = localEngine.id,
                            fallbackTo = onlineEngine.id,
                            fallbackReason = (localResult as? TranslationResult.Failure)?.userMessage
                        )
                        return onlineResult.copy(diagnostics = diag)
                    }
                }
                localResult
            }
        }
    }
}
