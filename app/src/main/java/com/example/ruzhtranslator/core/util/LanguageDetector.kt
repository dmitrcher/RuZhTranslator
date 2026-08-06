package com.example.ruzhtranslator.core.util

import com.example.ruzhtranslator.core.model.Language

/**
 * Utility object for detecting language scripts from text Unicode blocks.
 * Used to automatically align source and target language direction.
 */
object LanguageDetector {

    /**
     * Detects whether text is primarily Russian (Cyrillic) or Chinese (CJK ideographs).
     * Returns [Language.RUSSIAN] for Cyrillic text, [Language.CHINESE_SIMPLIFIED] for CJK text,
     * or `null` if the text contains no script-identifying characters or is balanced.
     */
    fun detectLanguage(text: String): Language? {
        if (text.isBlank()) return null

        var cyrillicCount = 0
        var cjkCount = 0

        val codePoints = text.codePoints().toArray()
        for (codePoint in codePoints) {
            val block = Character.UnicodeBlock.of(codePoint)
            if (block == Character.UnicodeBlock.CYRILLIC ||
                block == Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY
            ) {
                cyrillicCount++
            } else if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
                block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
                block == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION
            ) {
                cjkCount++
            }
        }

        return when {
            cyrillicCount > cjkCount -> Language.RUSSIAN
            cjkCount > cyrillicCount -> Language.CHINESE_SIMPLIFIED
            else -> null
        }
    }
}
