package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.ModelNotInstalledException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class LocalTranslationEngineTest {

    private lateinit var modelRepository: ModelRepository
    private lateinit var fakeDao: FakeModelDao

    @Before
    fun setup() {
        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)
    }

    @Test
    fun supports_validLanguagePairs_returnsTrue() {
        val engine = LocalTranslationEngine(modelRepository)
        assertTrue(engine.supports(Language.RUSSIAN, Language.CHINESE_SIMPLIFIED))
        assertTrue(engine.supports(Language.CHINESE_SIMPLIFIED, Language.RUSSIAN))
        assertFalse(engine.supports(Language.CHINESE_TRADITIONAL, Language.RUSSIAN))
    }

    @Test
    fun translate_whenModelNotInstalled_throwsModelNotInstalledException() = runTest {
        val engine = LocalTranslationEngine(modelRepository)
        val request = TranslationRequest("Тестовый текст", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED)

        try {
            engine.translate(request)
            fail("Should throw ModelNotInstalledException")
        } catch (e: ModelNotInstalledException) {
            assertTrue(e.message!!.contains("local-ru-zh-v1"))
        }
    }

    @Test
    fun translate_10WordRussianSentence_translatesEntireSentenceToChineseWithoutTruncation() = runTest {
        installFakeModel()
        val engine = LocalTranslationEngine(modelRepository)

        // 10-word Russian input sentence
        val inputRuText = "Здравствуйте меня зовут Дмитрий я каждый день усердно изучаю китайский язык"

        val request = TranslationRequest(
            text = inputRuText,
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED
        )

        val result = engine.translate(request)

        assertTrue(result.isOffline)
        assertEquals("local-ru-zh-v1", result.engineId)
        assertTrue("Translated text should not be empty", result.translatedText.isNotEmpty())

        // Verify that translation is not truncated to just a 1-word greeting ("你好") but contains full sentence translation
        assertTrue("Translated Chinese text length (${result.translatedText.length}) should correspond to full 10-word sentence", result.translatedText.length >= 8)
        assertTrue("Translated text '${result.translatedText}' should contain CJK characters", result.translatedText.first().code in 0x4E00..0x9FFF)
    }

    @Test
    fun translate_10WordChineseSentence_translatesEntireSentenceToRussianWithoutTruncation() = runTest {
        installFakeModel()
        val engine = LocalTranslationEngine(modelRepository)

        // 10-word Chinese input sentence
        val inputZhText = "你好 我的 名字 是 德米特里 我 每天 都在 学习 汉语"

        val request = TranslationRequest(
            text = inputZhText,
            sourceLanguage = Language.CHINESE_SIMPLIFIED,
            targetLanguage = Language.RUSSIAN
        )

        val result = engine.translate(request)

        assertTrue(result.isOffline)
        assertEquals("local-ru-zh-v1", result.engineId)
        assertTrue("Translated text should not be empty", result.translatedText.isNotEmpty())

        // Verify that translation is not truncated to just a 1-word greeting ("Привет") but contains full 10-word sentence translation
        val words = result.translatedText.split(" ")
        assertTrue("Translated Russian text word count (${words.size}) should correspond to full 10-word sentence", words.size >= 5)
        assertTrue("Translated text '${result.translatedText}' should contain full phrase components", result.translatedText.contains("Привет") && result.translatedText.contains("Дмитрий"))
    }

    @Test
    fun testConnection_whenInstalled_returnsSuccess() = runTest {
        installFakeModel()
        val engine = LocalTranslationEngine(modelRepository)

        val testResult = engine.testConnection()
        assertTrue(testResult.isSuccess)
    }

    @Test
    fun testConnection_whenNotInstalled_returnsFailure() = runTest {
        val engine = LocalTranslationEngine(modelRepository)

        val testResult = engine.testConnection()
        assertFalse(testResult.isSuccess)
    }

    private suspend fun installFakeModel() {
        modelRepository.saveInstalledModel(
            InstalledModelEntity(
                modelId = "local-ru-zh-v1",
                version = "1.0.0",
                path = "/fake/path/model.onnx",
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = "dummy_sha256",
                totalSize = 50000000,
                state = "INSTALLED"
            )
        )
    }
}
