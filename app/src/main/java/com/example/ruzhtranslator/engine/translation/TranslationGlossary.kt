package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.Language

/**
 * Custom terminology glossary interface.
 * Strictly decoupled from NLLB / ONNX neural translation engine.
 * Dictionary lookup fallback is completely disabled (Pure Neural Translation Only).
 */
interface TranslationGlossary {
    val isEnabled: Boolean
    fun lookup(text: String, sourceLang: Language, targetLang: Language): GlossaryResult?
}

data class GlossaryResult(
    val translatedText: String,
    val matchedEntries: List<String>
)

object DefaultTranslationGlossary : TranslationGlossary {
    override var isEnabled: Boolean = false

    override fun lookup(text: String, sourceLang: Language, targetLang: Language): GlossaryResult? {
        // Purged hardcoded dictionary mapping. Pure Neural Translation (NLLB ONNX) only.
        return null
    }
}

object DisabledTranslationGlossary : TranslationGlossary {
    override val isEnabled: Boolean = false
    override fun lookup(text: String, sourceLang: Language, targetLang: Language): GlossaryResult? = null
}
