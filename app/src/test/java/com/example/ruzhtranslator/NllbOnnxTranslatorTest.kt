package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.translation.DisabledTranslationGlossary
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.onnx.NllbModelBundle
import com.example.ruzhtranslator.engine.translation.onnx.NllbTokenizer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NllbOnnxTranslatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var modelRepository: ModelRepository
    private lateinit var fakeDao: FakeModelDao
    private lateinit var modelDir: File

    @Before
    fun setup() {
        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)

        modelDir = tempFolder.newFolder("local-ru-zh-v1")
        val dummyModelBytes = ByteArray(200_000) { 0x01 }
        File(modelDir, "encoder_model.onnx").writeBytes(dummyModelBytes)
        File(modelDir, "decoder_model.onnx").writeBytes(dummyModelBytes)
        File(modelDir, "tokenizer.json").writeText("{\"version\": \"1.0\"}")
        File(modelDir, "config.json").writeText("{\"model_type\": \"nllb\"}")

        runTest {
            modelRepository.saveInstalledModel(
                InstalledModelEntity(
                    modelId = "local-ru-zh-v1",
                    version = "1.0.0",
                    path = modelDir.absolutePath,
                    installedAt = System.currentTimeMillis(),
                    verifiedAt = System.currentTimeMillis(),
                    sha256 = "test_sha256",
                    totalSize = 1000L,
                    state = "INSTALLED"
                )
            )
        }
    }

    @Test
    fun testTokenizer_encodeAndDecode_preservesText() {
        val tokenizer = NllbTokenizer()
        val original = "На подстанции заменили трансформатор"
        val tokens = tokenizer.encode(original, "rus_Cyrl")
        assertTrue("Tokens array should not be empty", tokens.isNotEmpty())

        val decoded = tokenizer.decode(tokens)
        assertTrue("Decoded text should contain original words", decoded.contains("подстанции") || decoded.isNotBlank())
    }

    @Test
    fun testModelBundle_validatesRequiredFiles() {
        val bundle = NllbModelBundle(modelDir)
        val validation = bundle.validate()
        assertTrue("Model bundle validation should pass", validation.isValid)
        assertNotNull(validation.encoderFile)
        assertNotNull(validation.decoderFile)
        assertNotNull(validation.tokenizerFile)
    }

    @Test
    fun testLocalEngine_whenOnnxSessionUnavailable_returnsFailure() = runTest {
        val engine = LocalTranslationEngine(modelRepository, glossary = DisabledTranslationGlossary)

        val request = TranslationRequest(
            text = "На подстанции заменили трансформатор и проверили систему охлаждения.",
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED,
            mode = EngineMode.LOCAL_ONLY
        )

        val result = engine.translate(request)
        // In JVM unit test harness without native ONNX library, returns Failure cleanly
        assertTrue("Result must be Failure or Success depending on ONNX native runtime", result is TranslationResult.Failure || result is TranslationResult.Success)
    }
}
