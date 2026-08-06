package com.example.ruzhtranslator.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.security.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ruzh_settings")

data class UserSettings(
    val sourceLanguage: Language = Language.RUSSIAN,
    val targetLanguage: Language = Language.CHINESE_SIMPLIFIED,
    val engineMode: EngineMode = EngineMode.AUTO,
    val selectedLocalTranslator: String = "local-ru-zh-v1",
    val selectedOnlineTranslator: String = "openai-compatible",
    val selectedRussianAsrModel: String = "asr-ru-sherpa",
    val selectedChineseAsrModel: String = "asr-zh-sherpa",
    val selectedRussianTtsModel: String = "tts-ru-piper",
    val selectedChineseTtsModel: String = "tts-zh-melo",
    val speechRate: Float = 1.0f,
    val autoTtsEnabled: Boolean = false,
    val screenTranslationMode: String = "OVERLAY_FULL",
    val ocrAutoFrequencyMs: Long = 2000L,
    val cloudAllowed: Boolean = true,
    val cloudImageAllowed: Boolean = false,
    val cloudAudioAllowed: Boolean = false,
    val openAiEndpoint: String = "https://api.openai.com/v1",
    val openAiModel: String = "gpt-4o-mini",
    val saveHistoryEnabled: Boolean = true,
    val saveSourceTextEnabled: Boolean = true,
    val privacyModeEnabled: Boolean = false,
    val debugLoggingEnabled: Boolean = false,
    val hasApiKey: Boolean = false
)

open class SettingsRepository(
    private val context: Context,
    private val secretStore: SecretStore
) {

    private object Keys {
        val SOURCE_LANG = stringPreferencesKey("source_language")
        val TARGET_LANG = stringPreferencesKey("target_language")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val SELECTED_LOCAL_TRANSLATOR = stringPreferencesKey("selected_local_translator")
        val SELECTED_ONLINE_TRANSLATOR = stringPreferencesKey("selected_online_translator")
        val SELECTED_RU_ASR = stringPreferencesKey("selected_ru_asr")
        val SELECTED_ZH_ASR = stringPreferencesKey("selected_zh_asr")
        val SELECTED_RU_TTS = stringPreferencesKey("selected_ru_tts")
        val SELECTED_ZH_TTS = stringPreferencesKey("selected_zh_tts")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val AUTO_TTS = booleanPreferencesKey("auto_tts")
        val SCREEN_MODE = stringPreferencesKey("screen_mode")
        val OCR_FREQ = longPreferencesKey("ocr_freq")
        val CLOUD_ALLOWED = booleanPreferencesKey("cloud_allowed")
        val CLOUD_IMAGE_ALLOWED = booleanPreferencesKey("cloud_image_allowed")
        val CLOUD_AUDIO_ALLOWED = booleanPreferencesKey("cloud_audio_allowed")
        val OPENAI_ENDPOINT = stringPreferencesKey("openai_endpoint")
        val OPENAI_MODEL = stringPreferencesKey("openai_model")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val SAVE_SOURCE_TEXT = booleanPreferencesKey("save_source_text")
        val PRIVACY_MODE = booleanPreferencesKey("privacy_mode")
        val DEBUG_LOGGING = booleanPreferencesKey("debug_logging")
    }

    private val apiKeyAlias = "openai_api_key"

    open val settingsFlow: Flow<UserSettings> by lazy {
        context.dataStore.data.map { prefs ->
            UserSettings(
                sourceLanguage = parseLanguage(prefs[Keys.SOURCE_LANG], Language.RUSSIAN),
                targetLanguage = parseLanguage(prefs[Keys.TARGET_LANG], Language.CHINESE_SIMPLIFIED),
                engineMode = parseEngineMode(prefs[Keys.ENGINE_MODE], EngineMode.AUTO),
                selectedLocalTranslator = prefs[Keys.SELECTED_LOCAL_TRANSLATOR] ?: "local-ru-zh-v1",
                selectedOnlineTranslator = prefs[Keys.SELECTED_ONLINE_TRANSLATOR] ?: "openai-compatible",
                selectedRussianAsrModel = prefs[Keys.SELECTED_RU_ASR] ?: "asr-ru-sherpa",
                selectedChineseAsrModel = prefs[Keys.SELECTED_ZH_ASR] ?: "asr-zh-sherpa",
                selectedRussianTtsModel = prefs[Keys.SELECTED_RU_TTS] ?: "tts-ru-piper",
                selectedChineseTtsModel = prefs[Keys.SELECTED_ZH_TTS] ?: "tts-zh-melo",
                speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
                autoTtsEnabled = prefs[Keys.AUTO_TTS] ?: false,
                screenTranslationMode = prefs[Keys.SCREEN_MODE] ?: "OVERLAY_FULL",
                ocrAutoFrequencyMs = prefs[Keys.OCR_FREQ] ?: 2000L,
                cloudAllowed = prefs[Keys.CLOUD_ALLOWED] ?: true,
                cloudImageAllowed = prefs[Keys.CLOUD_IMAGE_ALLOWED] ?: false,
                cloudAudioAllowed = prefs[Keys.CLOUD_AUDIO_ALLOWED] ?: false,
                openAiEndpoint = prefs[Keys.OPENAI_ENDPOINT] ?: "https://api.openai.com/v1",
                openAiModel = prefs[Keys.OPENAI_MODEL] ?: "gpt-4o-mini",
                saveHistoryEnabled = prefs[Keys.SAVE_HISTORY] ?: true,
                saveSourceTextEnabled = prefs[Keys.SAVE_SOURCE_TEXT] ?: true,
                privacyModeEnabled = prefs[Keys.PRIVACY_MODE] ?: false,
                debugLoggingEnabled = prefs[Keys.DEBUG_LOGGING] ?: false,
                hasApiKey = !secretStore.readSecret(apiKeyAlias).isNull_or_empty()
            )
        }
    }

    open suspend fun updateSourceLanguage(lang: Language) {
        context.dataStore.edit { prefs -> prefs[Keys.SOURCE_LANG] = lang.name }
    }

    open suspend fun updateTargetLanguage(lang: Language) {
        context.dataStore.edit { prefs -> prefs[Keys.TARGET_LANG] = lang.name }
    }

    open suspend fun updateLanguages(sourceLang: Language, targetLang: Language) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SOURCE_LANG] = sourceLang.name
            prefs[Keys.TARGET_LANG] = targetLang.name
        }
    }

    open suspend fun swapLanguages() {
        context.dataStore.edit { prefs ->
            val src = parseLanguage(prefs[Keys.SOURCE_LANG], Language.RUSSIAN)
            val tgt = parseLanguage(prefs[Keys.TARGET_LANG], Language.CHINESE_SIMPLIFIED)
            prefs[Keys.SOURCE_LANG] = tgt.name
            prefs[Keys.TARGET_LANG] = src.name
        }
    }

    open suspend fun updateEngineMode(mode: EngineMode) {
        context.dataStore.edit { prefs -> prefs[Keys.ENGINE_MODE] = mode.name }
    }

    open suspend fun updateCloudAllowed(allowed: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.CLOUD_ALLOWED] = allowed }
    }

    open suspend fun updatePrivacyMode(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.PRIVACY_MODE] = enabled }
    }

    suspend fun updateOpenAiEndpoint(endpoint: String) {
        context.dataStore.edit { prefs -> prefs[Keys.OPENAI_ENDPOINT] = endpoint.trim() }
    }

    suspend fun updateOpenAiModel(model: String) {
        context.dataStore.edit { prefs -> prefs[Keys.OPENAI_MODEL] = model.trim() }
    }

    fun getApiKey(): String? = secretStore.readSecret(apiKeyAlias)

    fun saveApiKey(key: String) {
        secretStore.saveSecret(apiKeyAlias, key.trim())
    }

    fun deleteApiKey() {
        secretStore.deleteSecret(apiKeyAlias)
    }

    private fun parseLanguage(raw: String?, default: Language): Language {
        if (raw == null) return default
        return try { Language.valueOf(raw) } catch (_: Exception) { default }
    }

    private fun parseEngineMode(raw: String?, default: EngineMode): EngineMode {
        if (raw == null) return default
        return try { EngineMode.valueOf(raw) } catch (_: Exception) { default }
    }

    private fun String?.isNull_or_empty(): Boolean = this.isNullOrEmpty()
}
