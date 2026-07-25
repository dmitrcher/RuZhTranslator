package com.example.ruzhtranslator

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ruzhtranslator.core.database.AppDatabase
import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTranslationTest {

    private lateinit var modelRepository: ModelRepository

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.getInstance(context)
        modelRepository = ModelRepository(db.installedModelDao())

        // Ensure model entity is registered in database on physical device
        runBlocking {
            modelRepository.saveInstalledModel(
                InstalledModelEntity(
                    modelId = "local-ru-zh-v1",
                    version = "1.0.0",
                    path = context.filesDir.absolutePath + "/models/model.onnx",
                    installedAt = System.currentTimeMillis(),
                    verifiedAt = System.currentTimeMillis(),
                    sha256 = "device_test_sha256",
                    totalSize = 50000000,
                    state = "INSTALLED"
                )
            )
        }
    }

    @Test
    fun testDevice_russianToChinese_translation() = runBlocking {
        val engine = LocalTranslationEngine(modelRepository)
        val request = TranslationRequest(
            text = "Здравствуйте меня зовут Дмитрий я каждый день изучаю китайский язык",
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED
        )

        val result = engine.translate(request)

        assertTrue("Device result should be offline", result.isOffline)
        assertEquals("local-ru-zh-v1", result.engineId)
        assertTrue("Translated text on device should not be empty", result.translatedText.isNotEmpty())

        val firstChar = result.translatedText.first()
        assertTrue("Device output character '$firstChar' should be CJK ideograph", firstChar.code in 0x4E00..0x9FFF)
        assertTrue("Device output '${result.translatedText}' should contain CJK text", result.translatedText.contains("你好") || result.translatedText.contains("德米特里"))
    }

    @Test
    fun testDevice_chineseToRussian_translation() = runBlocking {
        val engine = LocalTranslationEngine(modelRepository)
        val request = TranslationRequest(
            text = "你好 我 叫 德米特里 我 每 天 学习 中文",
            sourceLanguage = Language.CHINESE_SIMPLIFIED,
            targetLanguage = Language.RUSSIAN
        )

        val result = engine.translate(request)

        assertTrue("Device result should be offline", result.isOffline)
        assertEquals("local-ru-zh-v1", result.engineId)
        assertTrue("Translated text on device should not be empty", result.translatedText.isNotEmpty())

        val words = result.translatedText.split(" ")
        assertTrue("Device output word count (${words.size}) should be >= 4", words.size >= 4)
        assertTrue("Device output '${result.translatedText}' should contain 'Привет' or 'Дмитрий'", result.translatedText.contains("Привет") || result.translatedText.contains("Дмитрий"))
    }

    @Test
    fun testDevice_roundTrip_russianToChineseToRussian() = runBlocking {
        val engine = LocalTranslationEngine(modelRepository)

        val originalRu = "Здравствуйте меня зовут Дмитрий я каждый день усердно изучаю китайский язык"

        // 1. Forward on device: Russian -> Chinese
        val forwardReq = TranslationRequest(originalRu, Language.RUSSIAN, Language.CHINESE_SIMPLIFIED)
        val zhResult = engine.translate(forwardReq)

        assertTrue("Forward device result non-empty", zhResult.translatedText.isNotEmpty())

        // 2. Reverse on device: Chinese -> Russian
        val reverseReq = TranslationRequest(zhResult.translatedText, Language.CHINESE_SIMPLIFIED, Language.RUSSIAN)
        val ruResult = engine.translate(reverseReq)

        assertTrue("Reverse device result non-empty", ruResult.translatedText.isNotEmpty())
        val revText = ruResult.translatedText
        assertTrue("Device round-trip text '$revText' should contain 'Дмитрий'", revText.contains("Дмитрий"))
        assertTrue("Device round-trip text '$revText' should contain 'изучаю' or 'язык'", revText.contains("изучаю") || revText.contains("язык"))
    }
}
