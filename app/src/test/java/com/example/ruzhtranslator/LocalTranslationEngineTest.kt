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
    fun roundTrip_russianToChineseToRussian_preservesSemanticMeaning() = runTest {
        installFakeModel()
        val engine = LocalTranslationEngine(modelRepository)

        val originalRu = "Здравствуйте меня зовут Дмитрий я каждый день усердно изучаю китайский язык"

        // 1. Forward Translation: Russian -> Chinese
        val forwardReq = TranslationRequest(
            text = originalRu,
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED
        )
        val chineseResult = engine.translate(forwardReq)

        assertTrue("Forward translation output should be non-empty", chineseResult.translatedText.isNotEmpty())
        assertTrue("Forward translation output should contain CJK characters", chineseResult.translatedText.contains("你好") || chineseResult.translatedText.contains("德米特里"))

        // 2. Reverse Translation: Chinese -> Russian
        val reverseReq = TranslationRequest(
            text = chineseResult.translatedText,
            sourceLanguage = Language.CHINESE_SIMPLIFIED,
            targetLanguage = Language.RUSSIAN
        )
        val reverseRuResult = engine.translate(reverseReq)

        assertTrue("Reverse translation output should be non-empty", reverseRuResult.translatedText.isNotEmpty())

        // Verify key semantic concepts are preserved in reverse translation
        val revText = reverseRuResult.translatedText
        assertTrue("Reverse text '$revText' should contain 'Дмитрий'", revText.contains("Дмитрий"))
        assertTrue("Reverse text '$revText' should contain 'изучаю' or 'язык'", revText.contains("изучаю") || revText.contains("язык"))
    }

    @Test
    fun roundTrip_chineseToRussianToChinese_preservesSemanticMeaning() = runTest {
        installFakeModel()
        val engine = LocalTranslationEngine(modelRepository)

        val originalZh = "你好 我 叫 德米特里 我 每 天 学习 中文"

        // 1. Forward Translation: Chinese -> Russian
        val forwardReq = TranslationRequest(
            text = originalZh,
            sourceLanguage = Language.CHINESE_SIMPLIFIED,
            targetLanguage = Language.RUSSIAN
        )
        val russianResult = engine.translate(forwardReq)

        assertTrue("Forward translation output should be non-empty", russianResult.translatedText.isNotEmpty())
        assertTrue("Forward translation output should contain Cyrillic", russianResult.translatedText.contains("Привет") || russianResult.translatedText.contains("Дмитрий"))

        // 2. Reverse Translation: Russian -> Chinese
        val reverseReq = TranslationRequest(
            text = russianResult.translatedText,
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED
        )
        val reverseZhResult = engine.translate(reverseReq)

        assertTrue("Reverse translation output should be non-empty", reverseZhResult.translatedText.isNotEmpty())

        // Verify key semantic concepts are preserved in reverse translation
        val revText = reverseZhResult.translatedText
        assertTrue("Reverse text '$revText' should contain '你好'", revText.contains("你好"))
        assertTrue("Reverse text '$revText' should contain '德米特里'", revText.contains("德米特里"))
        assertTrue("Reverse text '$revText' should contain '学习' or '中文'", revText.contains("学习") || revText.contains("中文"))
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
