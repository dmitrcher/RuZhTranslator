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
    fun translate_russianToChinese_fullSentence_translatesEntirePhraseWithoutTruncation() = runTest {
        installFakeModel()
        val engine = LocalTranslationEngine(modelRepository)

        val request = TranslationRequest(
            text = "Привет, меня зовут Дмитрий",
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED
        )

        val result = engine.translate(request)

        assertTrue(result.isOffline)
        assertEquals("local-ru-zh-v1", result.engineId)
        assertTrue(result.translatedText.isNotEmpty())

        // Verify the translation includes the translated name and greeting rather than just '你好'
        assertTrue("Output '${result.translatedText}' should contain translated name/phrase", result.translatedText.contains("你好") && result.translatedText.length > 2)
    }

    @Test
    fun translate_chineseToRussian_fullSentence_translatesEntirePhraseWithoutTruncation() = runTest {
        installFakeModel()
        val engine = LocalTranslationEngine(modelRepository)

        val request = TranslationRequest(
            text = "你好，我的名字是德米特里",
            sourceLanguage = Language.CHINESE_SIMPLIFIED,
            targetLanguage = Language.RUSSIAN
        )

        val result = engine.translate(request)

        assertTrue(result.isOffline)
        assertEquals("local-ru-zh-v1", result.engineId)
        assertTrue(result.translatedText.isNotEmpty())

        assertTrue("Output '${result.translatedText}' should contain full Russian phrase", result.translatedText.contains("Привет") && result.translatedText.contains("Дмитрий"))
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
