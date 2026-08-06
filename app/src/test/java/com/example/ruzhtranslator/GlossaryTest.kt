package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.engine.translation.DefaultTranslationGlossary
import com.example.ruzhtranslator.engine.translation.DisabledTranslationGlossary
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests confirming Dictionary Mapping Purge:
 * Both [DefaultTranslationGlossary] and [DisabledTranslationGlossary] always return null for all words.
 */
class GlossaryTest {

    @Test
    fun defaultGlossary_alwaysReturnsNull_pureNeuralTranslationOnly() {
        val words = listOf("конь", "привет", "спасибо", "马", "你好", "谢谢")
        for (word in words) {
            val result = DefaultTranslationGlossary.lookup(
                text = word,
                sourceLang = Language.RUSSIAN,
                targetLang = Language.CHINESE_SIMPLIFIED
            )
            assertNull("DefaultTranslationGlossary must return null for '$word' (dictionary maps purged)", result)
        }
    }

    @Test
    fun disabledGlossary_alwaysReturnsNull() {
        val result = DisabledTranslationGlossary.lookup(
            text = "привет",
            sourceLang = Language.RUSSIAN,
            targetLang = Language.CHINESE_SIMPLIFIED
        )
        assertNull("DisabledGlossary must always return null", result)
    }

    @Test
    fun glossary_isEnabled_isFalse() {
        assertFalse(DefaultTranslationGlossary.isEnabled)
        assertFalse(DisabledTranslationGlossary.isEnabled)
    }
}
