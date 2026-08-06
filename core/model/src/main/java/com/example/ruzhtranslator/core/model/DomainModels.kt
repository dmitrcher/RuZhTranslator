package com.example.ruzhtranslator.core.model

import kotlinx.serialization.Serializable

enum class Language {
    RUSSIAN,
    CHINESE_SIMPLIFIED,
    CHINESE_TRADITIONAL;

    fun getDisplayName(): String = when (this) {
        RUSSIAN -> "Русский"
        CHINESE_SIMPLIFIED -> "Упрощённый китайский"
        CHINESE_TRADITIONAL -> "Традиционный китайский"
    }

    fun toCode(): String = when (this) {
        RUSSIAN -> "ru"
        CHINESE_SIMPLIFIED -> "zh"
        CHINESE_TRADITIONAL -> "zh-TW"
    }

    fun toNllbCode(): String = when (this) {
        RUSSIAN -> "rus_Cyrl"
        CHINESE_SIMPLIFIED -> "zho_Hans"
        CHINESE_TRADITIONAL -> "zho_Hant"
    }
}

data class LanguagePair(
    val source: Language,
    val target: Language
)

enum class EngineMode {
    LOCAL_ONLY,
    ONLINE_ONLY,
    AUTO
}

enum class ModelType {
    ASR,
    TTS,
    TRANSLATION,
    OCR,
    VAD,
    PUNCTUATION
}

sealed interface ModelInstallState {
    data object NotInstalled : ModelInstallState
    data class Downloading(val progress: Float) : ModelInstallState
    data object Verifying : ModelInstallState
    data object Installed : ModelInstallState
    data class Failed(val message: String) : ModelInstallState
}

sealed interface EngineAvailability {
    data object Available : EngineAvailability
    data class ModelNotInstalled(val modelId: String) : EngineAvailability
    data class ModelCorrupt(val modelId: String, val reason: String) : EngineAvailability
    data class RuntimeUnavailable(val reason: String) : EngineAvailability
    data class UnsupportedLanguagePair(val pair: LanguagePair) : EngineAvailability
    data class ConfigurationMissing(val detail: String) : EngineAvailability
    data class TemporarilyUnavailable(val reason: String) : EngineAvailability
}

@Serializable
data class ModelFileDescriptor(
    val relativePath: String,
    val sha256: String,
    val sizeBytes: Long
)

@Serializable
data class ModelDescriptor(
    val id: String,
    val displayName: String,
    val type: ModelType,
    val language: Language? = null,
    val version: String,
    val downloadUrl: String,
    val downloadSizeBytes: Long? = null,
    val installedSizeBytes: Long? = null,
    val sha256: String,
    val licenseName: String,
    val licenseUrl: String? = null,
    val runtime: String,
    val enabled: Boolean = true,
    val comment: String? = null,
    val files: List<ModelFileDescriptor> = emptyList()
)

data class ModelUiItem(
    val descriptor: ModelDescriptor,
    val state: ModelInstallState
)

data class TranslationRequest(
    val text: String,
    val sourceLanguage: Language,
    val targetLanguage: Language,
    val mode: EngineMode = EngineMode.AUTO
)

enum class TranslationBackend {
    NLLB_ONNX,
    OPENAI_COMPATIBLE,
    CUSTOM_GLOSSARY,
    TEST_FAKE,
    NONE
}

sealed interface TypedFailure {
    sealed interface TranslationFailure : TypedFailure {
        data class ModelNotInstalled(val modelId: String) : TranslationFailure
        data class ModelCorrupt(val modelId: String, val details: String) : TranslationFailure
        data class RuntimeLoadFailed(val message: String) : TranslationFailure
        data class UnsupportedPair(val pair: LanguagePair) : TranslationFailure
        data object MissingApiKey : TranslationFailure
        data object CloudDisabled : TranslationFailure
        data object PrivacyModeEnabled : TranslationFailure
        data class NetworkFailure(val message: String) : TranslationFailure
        data class RateLimited(val retryAfterSeconds: Int?) : TranslationFailure
        data class InvalidServerResponse(val statusCode: Int, val body: String?) : TranslationFailure
        data object Cancelled : TranslationFailure
    }

    sealed interface SpeechFailure : TypedFailure {
        data class MicrophonePermissionDenied(val message: String) : SpeechFailure
        data class ModelMissing(val modelId: String) : SpeechFailure
        data class AudioRecordFailed(val code: Int) : SpeechFailure
        data class SynthesisFailed(val message: String) : SpeechFailure
    }

    sealed interface ScreenTranslationFailure : TypedFailure {
        data object MediaProjectionPermissionDenied : ScreenTranslationFailure
        data class OcrFailed(val message: String) : ScreenTranslationFailure
        data class FrameCaptureFailed(val reason: String) : ScreenTranslationFailure
    }
}
