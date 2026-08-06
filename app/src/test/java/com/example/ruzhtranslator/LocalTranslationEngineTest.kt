package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.translation.DisabledTranslationGlossary
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalTranslationEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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
    fun tokenizer_mapsNllbLanguageCodes() {
        assertEquals("rus_Cyrl", Language.RUSSIAN.toNllbCode())
        assertEquals("zho_Hans", Language.CHINESE_SIMPLIFIED.toNllbCode())
        assertEquals("zho_Hant", Language.CHINESE_TRADITIONAL.toNllbCode())
    }

    @Test
    fun translate_withoutModel_returnsFailure_evenForPreviouslyMappedWords() = runTest {
        val engine = LocalTranslationEngine(modelRepository)
        val words = listOf("привет", "конь", "спасибо", "электрификация", "你好", "马", "谢谢")

        for (word in words) {
            val sourceLang = if (word.contains(Regex("[a-zA-Zа-яА-Я]"))) Language.RUSSIAN else Language.CHINESE_SIMPLIFIED
            val targetLang = if (sourceLang == Language.RUSSIAN) Language.CHINESE_SIMPLIFIED else Language.RUSSIAN
            val request = TranslationRequest(word, sourceLang, targetLang, EngineMode.LOCAL_ONLY)

            val result = engine.translate(request)

            assertTrue("Result for '$word' must be Failure when ONNX model is missing", result is TranslationResult.Failure)
            val failure = result as TranslationResult.Failure
            assertEquals("Error for '$word' must be MODEL_NOT_INSTALLED", TranslationError.MODEL_NOT_INSTALLED, failure.error)
            assertEquals("Backend for '$word' must be NONE, not DICTIONARY_PROTOTYPE", TranslationBackend.NONE, failure.diagnostics.selectedBackend)
            assertFalse(failure.diagnostics.glossaryApplied)
        }
    }

    @Test
    fun localTranslation_neverProducesDictionaryPrototypeBackend() = runTest {
        val engine = LocalTranslationEngine(modelRepository)
        val request = TranslationRequest("привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.LOCAL_ONLY)

        val result = engine.translate(request)
        if (result is TranslationResult.Success) {
            assertNotEquals(TranslationBackend.DICTIONARY_PROTOTYPE, result.diagnostics.selectedBackend)
        } else if (result is TranslationResult.Failure) {
            assertNotEquals(TranslationBackend.DICTIONARY_PROTOTYPE, result.diagnostics.selectedBackend)
        }
    }

    @Test
    fun testConnection_whenInstalled_returnsSuccess() = runBlocking {
        val folder = tempFolder.newFolder("local-ru-zh-v1")
        File(folder, "encoder_model.onnx").writeBytes("test".toByteArray())
        File(folder, "decoder_model.onnx").writeBytes("test".toByteArray())
        File(folder, "tokenizer.json").writeText("{\"version\": \"1.0\"}")

        fakeDao.insertOrUpdate(
            InstalledModelEntity(
                modelId = "local-ru-zh-v1",
                version = "1.0.0",
                path = folder.absolutePath,
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = "sha256",
                totalSize = 100L,
                state = "INSTALLED"
            )
        )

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
}
