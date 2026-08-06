package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.core.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class OpenAiCompatibleTranslationEngine(
    private val settingsRepository: SettingsRepository
) : TranslationEngine {

    override val id: String = "openai-compat"
    override val displayName: String = "Онлайн API (OpenAI-compatible)"
    override val isOffline: Boolean = false

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    override fun supports(sourceLanguage: Language, targetLanguage: Language): Boolean = true

    override suspend fun translate(request: TranslationRequest): TranslationResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val sourceNllbCode = request.sourceLanguage.toNllbCode()
        val targetNllbCode = request.targetLanguage.toNllbCode()

        val settings = settingsRepository.settingsFlow.first()
        if (settings.privacyModeEnabled || !settings.cloudAllowed) {
            val latency = System.currentTimeMillis() - startTime
            return@withContext TranslationResult.Failure(
                error = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK,
                userMessage = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK.getLocalizedMessage(),
                engineId = id,
                isOffline = false,
                latencyMs = latency,
                diagnostics = TranslationDiagnostics(
                    requestedEngineMode = request.mode,
                    selectedBackend = TranslationBackend.NONE,
                    modelId = "openai-compat",
                    sourceLanguageCode = sourceNllbCode,
                    targetLanguageCode = targetNllbCode,
                    errorCode = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK.name,
                    latencyMs = latency
                )
            )
        }

        val apiKey = settingsRepository.getApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext translateViaFreeWebApi(
                text = request.text,
                sourceLanguage = request.sourceLanguage,
                targetLanguage = request.targetLanguage,
                startTime = startTime,
                mode = request.mode,
                sourceNllbCode = sourceNllbCode,
                targetNllbCode = targetNllbCode
            )
        }

        var endpoint = settings.openAiEndpoint.removeSuffix("/")
        if (endpoint.isEmpty()) endpoint = "https://api.openai.com/v1"
        var model = settings.openAiModel
        if (model.isEmpty()) model = "gpt-4o-mini"

        val systemPrompt = "You are a professional translator. Translate the given text from ${request.sourceLanguage.getDisplayName()} to ${request.targetLanguage.getDisplayName()}. Output only the translation without any explanations or quotation marks."

        val requestPayload = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                }
                addJsonObject {
                    put("role", "user")
                    put("content", request.text)
                }
            }
            put("temperature", 0.3)
        }

        val requestUrl = "$endpoint/chat/completions"
        val requestBody = requestPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val httpRequest = Request.Builder()
            .url(requestUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(requestBody)
            .build()

        try {
            val response = client.newCall(httpRequest).execute()
            if (!response.isSuccessful) {
                val code = response.code
                val latency = System.currentTimeMillis() - startTime
                return@withContext TranslationResult.Failure(
                    error = TranslationError.ONLINE_API_UNAVAILABLE,
                    userMessage = "HTTP ошибка $code при вызове онлайн API: ${response.message}",
                    engineId = id,
                    isOffline = false,
                    latencyMs = latency,
                    diagnostics = TranslationDiagnostics(
                        requestedEngineMode = request.mode,
                        selectedBackend = TranslationBackend.NONE,
                        modelId = model,
                        sourceLanguageCode = sourceNllbCode,
                        targetLanguageCode = targetNllbCode,
                        errorCode = TranslationError.ONLINE_API_UNAVAILABLE.name,
                        latencyMs = latency
                    )
                )
            }

            val responseBody = response.body?.string() ?: throw Exception("Пустой ответ от сервера")
            val jsonElement = json.parseToJsonElement(responseBody).jsonObject
            val translated = jsonElement["choices"]
                ?.jsonArray?.getOrNull(0)
                ?.jsonObject?.get("message")
                ?.jsonObject?.get("content")
                ?.jsonPrimitive?.content?.trim()
                ?: throw Exception("Не удалось распарсить ответ перевода")

            val latency = System.currentTimeMillis() - startTime
            TranslationResult.Success(
                translatedText = translated,
                engineId = id,
                isOffline = false,
                latencyMs = latency,
                diagnostics = TranslationDiagnostics(
                    requestedEngineMode = request.mode,
                    selectedBackend = TranslationBackend.OPENAI_COMPATIBLE,
                    modelId = model,
                    sourceLanguageCode = sourceNllbCode,
                    targetLanguageCode = targetNllbCode,
                    latencyMs = latency
                )
            )
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            TranslationResult.Failure(
                error = TranslationError.ONLINE_API_UNAVAILABLE,
                userMessage = "Ошибка сетевого соединения с облачным API: ${e.message}",
                engineId = id,
                isOffline = false,
                latencyMs = latency,
                diagnostics = TranslationDiagnostics(
                    requestedEngineMode = request.mode,
                    selectedBackend = TranslationBackend.NONE,
                    modelId = model,
                    sourceLanguageCode = sourceNllbCode,
                    targetLanguageCode = targetNllbCode,
                    errorCode = TranslationError.ONLINE_API_UNAVAILABLE.name,
                    latencyMs = latency
                )
            )
        }
    }

    override suspend fun testConnection(): EngineTestResult = withContext(Dispatchers.IO) {
        val apiKey = settingsRepository.getApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext EngineTestResult(false, "API-ключ не настроен")
        }
        return@withContext try {
            val req = TranslationRequest("Hello", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED)
            val res = translate(req)
            if (res is TranslationResult.Success) {
                EngineTestResult(true, "Подключение успешно (Задержка: ${res.latencyMs} мс)", res.latencyMs)
            } else {
                EngineTestResult(false, "Ошибка подключения онлайн API")
            }
        } catch (e: Exception) {
            EngineTestResult(false, "Ошибка подключения: ${e.message}")
        }
    }

    private fun translateViaFreeWebApi(
        text: String,
        sourceLanguage: Language,
        targetLanguage: Language,
        startTime: Long,
        mode: EngineMode,
        sourceNllbCode: String,
        targetNllbCode: String
    ): TranslationResult {
        return try {
            val sl = when (sourceLanguage) {
                Language.RUSSIAN -> "ru"
                Language.CHINESE_SIMPLIFIED -> "zh-CN"
                Language.CHINESE_TRADITIONAL -> "zh-TW"
            }
            val tl = when (targetLanguage) {
                Language.RUSSIAN -> "ru"
                Language.CHINESE_SIMPLIFIED -> "zh-CN"
                Language.CHINESE_TRADITIONAL -> "zh-TW"
            }
            val encodedText = java.net.URLEncoder.encode(text, "UTF-8")
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tl&dt=t&q=$encodedText"

            val httpReq = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .get()
                .build()

            client.newCall(httpReq).execute().use { response ->
                if (!response.isSuccessful) {
                    val latency = System.currentTimeMillis() - startTime
                    return TranslationResult.Failure(
                        error = TranslationError.ONLINE_API_UNAVAILABLE,
                        userMessage = "Ошибка онлайн-перевода: HTTP ${response.code}",
                        engineId = id,
                        isOffline = false,
                        latencyMs = latency,
                        diagnostics = TranslationDiagnostics(
                            requestedEngineMode = mode,
                            selectedBackend = TranslationBackend.NONE,
                            modelId = "free-web-gtx",
                            sourceLanguageCode = sourceNllbCode,
                            targetLanguageCode = targetNllbCode,
                            errorCode = TranslationError.ONLINE_API_UNAVAILABLE.name,
                            latencyMs = latency
                        )
                    )
                }

                val bodyStr = response.body?.string() ?: ""
                val jsonElement = json.parseToJsonElement(bodyStr)
                val rawSentences = jsonElement.jsonArray.getOrNull(0)?.jsonArray ?: throw Exception("Пустой ответ от сервера перевода")
                val translatedText = rawSentences.mapNotNull { sentence ->
                    (sentence as? JsonArray)?.getOrNull(0)?.jsonPrimitive?.contentOrNull
                }.joinToString("")

                val latency = System.currentTimeMillis() - startTime
                TranslationResult.Success(
                    translatedText = translatedText,
                    engineId = "online-free-web",
                    isOffline = false,
                    latencyMs = latency,
                    diagnostics = TranslationDiagnostics(
                        requestedEngineMode = mode,
                        selectedBackend = TranslationBackend.OPENAI_COMPATIBLE,
                        modelId = "free-web-gtx",
                        modelLoaded = true,
                        sourceLanguageCode = sourceNllbCode,
                        targetLanguageCode = targetNllbCode,
                        inputTokenCount = text.length,
                        outputTokenCount = translatedText.length,
                        latencyMs = latency
                    )
                )
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            TranslationResult.Failure(
                error = TranslationError.ONLINE_API_UNAVAILABLE,
                userMessage = "Ошибка сетевого перевода: ${e.localizedMessage ?: e.message}",
                engineId = id,
                isOffline = false,
                latencyMs = latency,
                diagnostics = TranslationDiagnostics(
                    requestedEngineMode = mode,
                    selectedBackend = TranslationBackend.NONE,
                    modelId = "free-web-gtx",
                    sourceLanguageCode = sourceNllbCode,
                    targetLanguageCode = targetNllbCode,
                    errorCode = TranslationError.ONLINE_API_UNAVAILABLE.name,
                    latencyMs = latency
                )
            )
        }
    }
}
