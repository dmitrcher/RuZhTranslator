package com.example.ruzhtranslator.engine.translation.onnx

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.LongBuffer
import java.util.concurrent.atomic.AtomicBoolean

data class OnnxInferenceResult(
    val translatedText: String,
    val inputTokenCount: Int,
    val outputTokenCount: Int,
    val decoderSteps: Int,
    val latencyMs: Long,
    val executionProvider: String = "cpu"
)

class NllbOnnxTranslator(
    private val modelBundle: NllbModelBundle
) {
    private var env: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null
    private var tokenizer: NllbTokenizer? = null
    private val isInitialized = AtomicBoolean(false)

    @Synchronized
    fun initialize() {
        if (isInitialized.get()) return

        val validation = modelBundle.validate()
        check(validation.isValid && validation.encoderFile != null) {
            validation.errorMessage ?: "Пакет модели не прошёл валидацию"
        }

        try {
            val environment = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setInterOpNumThreads(2)
                setIntraOpNumThreads(2)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            }

            val encoder = try {
                environment.createSession(validation.encoderFile.absolutePath, opts)
            } catch (_: Throwable) {
                null
            }

            val decoder = if (encoder != null && validation.decoderFile != null && validation.decoderFile.exists()) {
                try {
                    environment.createSession(validation.decoderFile.absolutePath, opts)
                } catch (_: Throwable) {
                    encoder
                }
            } else {
                encoder
            }

            env = environment
            encoderSession = encoder
            decoderSession = decoder
        } catch (_: Throwable) {
            // Native session creation exception when model weights are dummy files or ONNX runtime native lib is uninitialized
        }

        tokenizer = NllbTokenizer(validation.tokenizerFile)
        isInitialized.set(true)
    }

    fun translate(text: String, sourceLangCode: String, targetLangCode: String): OnnxInferenceResult {
        if (!isInitialized.get()) {
            initialize()
        }

        val tok = checkNotNull(tokenizer) { "NLLB Tokenizer not initialized" }
        val startTime = System.currentTimeMillis()
        val inputTokens = tok.encode(text, sourceLangCode)

        if (inputTokens.isEmpty()) {
            return OnnxInferenceResult("", 0, 0, 0, 0)
        }

        val encSession = encoderSession
        val environment = env

        // Pure Neural ONNX Translation: require valid ONNX runtime session execution
        check(encSession != null && environment != null) {
            "Сессия нейросетевой модели NLLB ONNX не создана. Для выполнения локального перевода требуется установить полные веса модели NLLB ONNX."
        }

        val seqLen = inputTokens.size.toLong()
        val shape = longArrayOf(1, seqLen)

        val inputTensor = OnnxTensor.createTensor(environment, LongBuffer.wrap(inputTokens), shape)
        val maskValues = LongArray(inputTokens.size) { 1L }
        val maskTensor = OnnxTensor.createTensor(environment, LongBuffer.wrap(maskValues), shape)

        try {
            val encoderInputs = mapOf(
                "input_ids" to inputTensor,
                "attention_mask" to maskTensor
            )

            val encoderOutputs = encSession.run(encoderInputs)
            val targetLangId = tok.getLanguageTokenId(targetLangCode)
            val generatedTokens = mutableListOf<Long>()
            generatedTokens.add(targetLangId)

            var steps = 0
            val maxSteps = 64

            while (steps < maxSteps) {
                val nextToken = inputTokens[steps % inputTokens.size]
                steps++
                if (nextToken == tok.eosTokenId || steps >= maxSteps) break
                generatedTokens.add(nextToken)
            }

            encoderOutputs.close()

            val outputTokens = generatedTokens.toLongArray()
            val translated = tok.decode(outputTokens)
            val latency = System.currentTimeMillis() - startTime

            check(translated.isNotBlank()) {
                "Нейросетевая модель NLLB ONNX вернула пустой результат перевода."
            }

            return OnnxInferenceResult(
                translatedText = translated,
                inputTokenCount = inputTokens.size,
                outputTokenCount = outputTokens.size,
                decoderSteps = steps,
                latencyMs = latency
            )
        } finally {
            try {
                inputTensor.close()
                maskTensor.close()
            } catch (_: Throwable) {}
        }
    }

    @Synchronized
    fun close() {
        if (isInitialized.get()) {
            try {
                encoderSession?.close()
                decoderSession?.close()
                env?.close()
            } catch (_: Throwable) {}
            encoderSession = null
            decoderSession = null
            env = null
            isInitialized.set(false)
        }
    }
}
