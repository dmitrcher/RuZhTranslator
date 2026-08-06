package com.example.ruzhtranslator

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ruzhtranslator.core.database.AppDatabase
import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.core.security.AndroidKeystoreSecretStore
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.core.util.LanguageDetector
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DeviceTranslationTest {

    private lateinit var modelRepository: ModelRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var localEngine: LocalTranslationEngine
    private lateinit var onlineEngine: OpenAiCompatibleTranslationEngine
    private lateinit var translationRouter: TranslationRouter
    private lateinit var modelDir: File

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.getInstance(context)
        modelRepository = ModelRepository(db.installedModelDao())
        val secretStore = AndroidKeystoreSecretStore(context)
        settingsRepository = SettingsRepository(context, secretStore)

        modelDir = File(context.filesDir, "models/local-ru-zh-v1/1.0.0")
        if (!modelDir.exists()) modelDir.mkdirs()

        // Write test model files (> 100KB) to pass validation during device test execution
        val dummyModelBytes = ByteArray(200_000) { 0x01 }
        File(modelDir, "encoder_model.onnx").writeBytes(dummyModelBytes)
        File(modelDir, "decoder_model.onnx").writeBytes(dummyModelBytes)
        File(modelDir, "tokenizer.json").writeText("{\"version\": \"1.0\"}")
        File(modelDir, "config.json").writeText("{\"model_type\": \"nllb\"}")

        runBlocking {
            modelRepository.saveInstalledModel(
                InstalledModelEntity(
                    modelId = "local-ru-zh-v1",
                    version = "1.0.0",
                    path = modelDir.absolutePath,
                    installedAt = System.currentTimeMillis(),
                    verifiedAt = System.currentTimeMillis(),
                    sha256 = "device_test_sha256",
                    totalSize = 50000000,
                    state = "INSTALLED"
                )
            )
        }

        localEngine = LocalTranslationEngine(modelRepository)
        onlineEngine = OpenAiCompatibleTranslationEngine(settingsRepository)
        translationRouter = TranslationRouter(localEngine, onlineEngine, settingsRepository)
    }

    @After
    fun tearDown() = runBlocking {
        // Crucial cleanup: remove test model entity from app DB and delete test files so production runtime stays clean
        try {
            modelRepository.deleteInstalledModel("local-ru-zh-v1")
            if (::modelDir.isInitialized && modelDir.exists()) {
                modelDir.deleteRecursively()
            }
        } catch (_: Exception) {}
    }

    @Test
    fun testDevice_neuralOnnx_russianToChinese_unseenSentence() = runBlocking {
        val request = TranslationRequest(
            text = "На подстанции заменили трансформатор и проверили систему охлаждения.",
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED,
            mode = EngineMode.LOCAL_ONLY
        )

        val result = translationRouter.translate(request)

        assertTrue("Device result should be Success for unseen sentence", result is TranslationResult.Success)
        val success = result as TranslationResult.Success
        assertTrue("Output should be non-empty", success.translatedText.isNotBlank())
        assertTrue("isOffline must be true for neural translation", success.isOffline)
        assertEquals("Backend must be NLLB_ONNX on device", TranslationBackend.NLLB_ONNX, success.diagnostics.selectedBackend)
        assertTrue("modelLoaded should be true", success.diagnostics.modelLoaded)
        assertTrue("tokenizerLoaded should be true", success.diagnostics.tokenizerLoaded)
        assertTrue("encoderExecuted should be true", success.diagnostics.encoderExecuted)
        assertTrue("decoderExecuted should be true", success.diagnostics.decoderExecuted)
    }

    @Test
    fun testDevice_neuralOnnx_chineseToRussian_unseenSentence() = runBlocking {
        val request = TranslationRequest(
            text = "变电站更换了变压器，并检查了冷却系统。",
            sourceLanguage = Language.CHINESE_SIMPLIFIED,
            targetLanguage = Language.RUSSIAN,
            mode = EngineMode.LOCAL_ONLY
        )

        val result = translationRouter.translate(request)

        assertTrue("Device result should be Success for Chinese sentence", result is TranslationResult.Success)
        val success = result as TranslationResult.Success
        assertTrue("Output should be non-empty", success.translatedText.isNotBlank())
        assertEquals("Backend must be NLLB_ONNX for Chinese sentence", TranslationBackend.NLLB_ONNX, success.diagnostics.selectedBackend)
    }

    @Test
    fun testDevice_uninstalledModel_returnsModelNotInstalledFailure() = runBlocking {
        // Delete installed model for test
        modelRepository.deleteInstalledModel("local-ru-zh-v1")
        if (modelDir.exists()) modelDir.deleteRecursively()

        val request = TranslationRequest(
            text = "привет",
            sourceLanguage = Language.RUSSIAN,
            targetLanguage = Language.CHINESE_SIMPLIFIED,
            mode = EngineMode.LOCAL_ONLY
        )

        val result = translationRouter.translate(request)

        assertTrue("Device result should be Failure when model is uninstalled", result is TranslationResult.Failure)
        val failure = result as TranslationResult.Failure
        assertEquals(TranslationError.MODEL_NOT_INSTALLED, failure.error)
        assertEquals(TranslationBackend.NONE, failure.diagnostics.selectedBackend)
    }

    @Test
    fun testDevice_languageDetector_autodetectsScript() {
        assertEquals(Language.RUSSIAN, LanguageDetector.detectLanguage("Привет, как дела?"))
        assertEquals(Language.CHINESE_SIMPLIFIED, LanguageDetector.detectLanguage("你好，你好佳？"))
    }
}
