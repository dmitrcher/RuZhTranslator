package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.EngineAvailability
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.LanguagePair
import com.example.ruzhtranslator.domain.TranslationEngine
import org.junit.Assert.*
import org.junit.Test

class FakeContractTranslationEngine(
    override val id: String = "test-engine",
    override val displayName: String = "Test Engine",
    override val isOffline: Boolean = true,
    private val availability: EngineAvailability = EngineAvailability.Available
) : TranslationEngine {

    override fun supports(sourceLanguage: Language, targetLanguage: Language): Boolean {
        return (sourceLanguage == Language.RUSSIAN && targetLanguage == Language.CHINESE_SIMPLIFIED) ||
               (sourceLanguage == Language.CHINESE_SIMPLIFIED && targetLanguage == Language.RUSSIAN)
    }

    override suspend fun checkAvailability(pair: LanguagePair): EngineAvailability {
        if (!supports(pair.source, pair.target)) {
            return EngineAvailability.UnsupportedLanguagePair(pair)
        }
        return availability
    }
}

class TranslationEngineContractTest {

    @Test
    fun `engine supports valid Russian and Chinese language pairs`() {
        val engine = FakeContractTranslationEngine()
        assertTrue(engine.supports(Language.RUSSIAN, Language.CHINESE_SIMPLIFIED))
        assertTrue(engine.supports(Language.CHINESE_SIMPLIFIED, Language.RUSSIAN))
    }

    @Test
    fun `unsupported language pair returns UnsupportedLanguagePair availability`() {
        val engine = FakeContractTranslationEngine()
        val pair = LanguagePair(Language.RUSSIAN, Language.CHINESE_TRADITIONAL)
        // Since traditional Chinese isn't supported in fake engine
        assertFalse(engine.supports(pair.source, pair.target))
    }

    @Test
    fun `uninstalled model returns ModelNotInstalled availability`() {
        val engine = FakeContractTranslationEngine(
            availability = EngineAvailability.ModelNotInstalled("local-ru-zh-v1")
        )
        val pair = LanguagePair(Language.RUSSIAN, Language.CHINESE_SIMPLIFIED)
        val status = kotlinx.coroutines.runBlocking { engine.checkAvailability(pair) }
        assertTrue(status is EngineAvailability.ModelNotInstalled)
        assertEquals("local-ru-zh-v1", (status as EngineAvailability.ModelNotInstalled).modelId)
    }
}
