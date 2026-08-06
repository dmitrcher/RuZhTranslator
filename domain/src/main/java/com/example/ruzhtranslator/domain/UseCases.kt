package com.example.ruzhtranslator.domain

import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.LanguagePair
import com.example.ruzhtranslator.core.model.TranslationRequest

class TranslateTextUseCase(
    private val translationPolicy: TranslationPolicy = DefaultTranslationPolicy()
) {
    fun preparePlan(
        text: String,
        sourceLanguage: Language,
        targetLanguage: Language,
        mode: EngineMode,
        privacyModeEnabled: Boolean,
        cloudAllowedSetting: Boolean,
        isLocalModelAvailable: Boolean
    ): EitherPlan {
        val pair = LanguagePair(sourceLanguage, targetLanguage)
        return translationPolicy.createPlan(
            mode = mode,
            pair = pair,
            privacyModeEnabled = privacyModeEnabled,
            cloudAllowedSetting = cloudAllowedSetting,
            isLocalModelAvailable = isLocalModelAvailable
        )
    }
}
