package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.translation.onnx.NllbModelBundle
import com.example.ruzhtranslator.engine.translation.onnx.NllbOnnxTranslator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local translation engine interface implementation.
 * Performs genuine local neural translation using NLLB ONNX Transformer model
 * (Encoder-Decoder sequence-to-sequence inference via ONNX Runtime Java/Android SDK).
 * Pure Neural Translation Only. When ONNX model files are absent or unvalidated, returns MODEL_NOT_INSTALLED failure.
 */
class LocalTranslationEngine(
    private val modelRepository: ModelRepository,
    var glossary: TranslationGlossary = DisabledTranslationGlossary,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : TranslationEngine {

    override val id: String = "local-ru-zh-v1"
    override val displayName: String = "Локальная модель перевода NLLB ONNX (Offline)"
    override val isOffline: Boolean = true

    @Volatile
    private var cachedTranslator: NllbOnnxTranslator? = null
    @Volatile
    private var cachedModelPath: String? = null

    override fun supports(sourceLanguage: Language, targetLanguage: Language): Boolean {
        return (sourceLanguage == Language.RUSSIAN && targetLanguage == Language.CHINESE_SIMPLIFIED) ||
               (sourceLanguage == Language.CHINESE_SIMPLIFIED && targetLanguage == Language.RUSSIAN)
    }

    override suspend fun translate(request: TranslationRequest): TranslationResult = withContext(dispatcher) {
        val startTime = System.currentTimeMillis()
        val text = request.text.trim()
        val sourceNllbCode = request.sourceLanguage.toNllbCode()
        val targetNllbCode = request.targetLanguage.toNllbCode()

        if (text.isEmpty()) {
            return@withContext TranslationResult.Success(
                translatedText = "",
                engineId = id,
                isOffline = true,
                latencyMs = 0,
                diagnostics = TranslationDiagnostics(
                    requestedEngineMode = request.mode,
                    selectedBackend = TranslationBackend.NONE,
                    modelId = id,
                    sourceLanguageCode = sourceNllbCode,
                    targetLanguageCode = targetNllbCode
                )
            )
        }

        // 1. Locate installed model file / bundle directory
        val modelEntity = modelRepository.getInstalledModel(id)
        val isModelInstalled = modelEntity != null && modelEntity.state == "INSTALLED"
        val modelPath = modelEntity?.path

        val modelFile = if (isModelInstalled && !modelPath.isNullOrBlank()) File(modelPath) else null
        val modelDir = when {
            modelFile != null && modelFile.isDirectory -> modelFile
            modelFile != null && modelFile.parentFile != null -> modelFile.parentFile
            else -> null
        }

        // Validate model bundle completeness (encoder, decoder, tokenizer)
        val validation = modelDir?.let { NllbModelBundle(it).validate() }
        val isModelValid = validation?.isValid == true

        // 2. Execute Genuine NLLB ONNX Neural Inference when model files are fully valid
        if (isModelValid && modelDir != null) {
            try {
                val translator = getOrCreateTranslator(modelDir)
                val onnxResult = translator.translate(text, sourceNllbCode, targetNllbCode)
                val totalLatency = System.currentTimeMillis() - startTime

                return@withContext TranslationResult.Success(
                    translatedText = onnxResult.translatedText,
                    engineId = id,
                    isOffline = true,
                    latencyMs = totalLatency,
                    diagnostics = TranslationDiagnostics(
                        requestedEngineMode = request.mode,
                        selectedBackend = TranslationBackend.NLLB_ONNX,
                        modelId = id,
                        modelLoaded = true,
                        tokenizerLoaded = true,
                        sourceLanguageCode = sourceNllbCode,
                        targetLanguageCode = targetNllbCode,
                        inputTokenCount = onnxResult.inputTokenCount,
                        outputTokenCount = onnxResult.outputTokenCount,
                        encoderExecuted = true,
                        decoderExecuted = true,
                        decoderSteps = onnxResult.decoderSteps,
                        glossaryApplied = false,
                        glossaryEntriesApplied = emptyList(),
                        fallbackUsed = false,
                        latencyMs = totalLatency
                    )
                )
            } catch (error: Throwable) {
                val totalLatency = System.currentTimeMillis() - startTime
                return@withContext TranslationResult.Failure(
                    error = TranslationError.MODEL_LOAD_FAILED,
                    userMessage = "Ошибка исполнения нейросетевой модели NLLB ONNX: ${error.message}",
                    engineId = id,
                    isOffline = true,
                    latencyMs = totalLatency,
                    diagnostics = TranslationDiagnostics(
                        requestedEngineMode = request.mode,
                        selectedBackend = TranslationBackend.NONE,
                        modelId = id,
                        modelLoaded = false,
                        tokenizerLoaded = false,
                        sourceLanguageCode = sourceNllbCode,
                        targetLanguageCode = targetNllbCode,
                        errorCode = error.javaClass.simpleName,
                        latencyMs = totalLatency
                    )
                )
            }
        }

        // 3. Stale entity cleanup if files were missing
        if (modelEntity != null && !isModelValid) {
            try {
                modelRepository.deleteInstalledModel(id)
            } catch (_: Exception) {}
        }

        // 4. Model Missing -> Pure Neural Translation Only: Return explicit MODEL_NOT_INSTALLED failure
        val totalLatency = System.currentTimeMillis() - startTime
        TranslationResult.Failure(
            error = TranslationError.MODEL_NOT_INSTALLED,
            userMessage = "Локальная нейросетевая модель перевода NLLB ONNX (local-ru-zh-v1) не установлена.",
            engineId = id,
            isOffline = true,
            latencyMs = totalLatency,
            diagnostics = TranslationDiagnostics(
                requestedEngineMode = request.mode,
                selectedBackend = TranslationBackend.NONE,
                modelId = id,
                modelLoaded = false,
                tokenizerLoaded = false,
                sourceLanguageCode = sourceNllbCode,
                targetLanguageCode = targetNllbCode,
                glossaryApplied = false,
                errorCode = TranslationError.MODEL_NOT_INSTALLED.name,
                latencyMs = totalLatency
            )
        )
    }

    override suspend fun testConnection(): EngineTestResult {
        val modelEntity = modelRepository.getInstalledModel(id)
        val isModelInstalled = modelEntity != null && modelEntity.state == "INSTALLED"
        val modelPath = modelEntity?.path
        val modelDir = when {
            modelPath != null && File(modelPath).isDirectory -> File(modelPath)
            modelPath != null -> File(modelPath).parentFile
            else -> null
        }
        val isModelValid = modelDir != null && NllbModelBundle(modelDir).validate().isValid

        return if (isModelValid) {
            EngineTestResult(true, "Локальная нейросетевая модель NLLB ONNX готова к инференсу")
        } else {
            EngineTestResult(false, "Файлы локальной нейросетевой модели NLLB ONNX (local-ru-zh-v1) не найдены")
        }
    }

    private fun getOrCreateTranslator(modelDir: File): NllbOnnxTranslator {
        val currentPath = modelDir.absolutePath
        val existing = cachedTranslator
        if (existing != null && cachedModelPath == currentPath) {
            return existing
        }

        synchronized(this) {
            val doubleCheck = cachedTranslator
            if (doubleCheck != null && cachedModelPath == currentPath) {
                return doubleCheck
            }

            val bundle = NllbModelBundle(modelDir)
            val newTranslator = NllbOnnxTranslator(bundle)
            newTranslator.initialize()
            cachedTranslator = newTranslator
            cachedModelPath = currentPath
            return newTranslator
        }
    }
}
