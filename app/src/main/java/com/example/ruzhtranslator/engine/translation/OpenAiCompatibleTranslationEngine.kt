package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.EngineTestResult
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.core.model.TranslationResult
import com.example.ruzhtranslator.core.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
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

    override val id: String = "openai-compatible"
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

        val apiKey = settingsRepository.getApiKey()
        if (apiKey.isNullOrBlank()) {
            throw ApiKeyMissingException("API-ключ не настроен. Укажите API-ключ в настройках.")
        }

        val settingsFlow = settingsRepository.settingsFlow
        var endpoint = "https://api.openai.com/v1"
        var model = "gpt-4o-mini"

        settingsRepository.settingsFlow.collect { s ->
            endpoint = s.openAiEndpoint.removeSuffix("/")
            model = s.openAiModel
            return@collect
        }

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

        val response = client.newCall(httpRequest).execute()
        if (!response.isSuccessful) {
            val code = response.code
            throw Exception("HTTP ошибка $code при вызове онлайн API: ${response.message}")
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
        TranslationResult(
            translatedText = translated,
            engineId = id,
            isOffline = false,
            latencyMs = latency
        )
    }

    override suspend fun testConnection(): EngineTestResult = withContext(Dispatchers.IO) {
        val apiKey = settingsRepository.getApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext EngineTestResult(false, "API-ключ не настроен")
        }
        return@withContext try {
            val req = TranslationRequest("Hello", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED)
            val res = translate(req)
            EngineTestResult(true, "Подключение успешно (Задержка: ${res.latencyMs} мс)", res.latencyMs)
        } catch (e: Exception) {
            EngineTestResult(false, "Ошибка подключения: ${e.message}")
        }
    }
}
