package com.example.ruzhtranslator.core.model

import kotlinx.serialization.Serializable

enum class Language {
    RUSSIAN,
    CHINESE_SIMPLIFIED,
    CHINESE_TRADITIONAL;

    fun getDisplayName(): String = when (this) {
        RUSSIAN -> "Русский"
        CHINESE_SIMPLIFIED -> "Упрощённый китайский"
        CHINESE_TRADITIONAL -> "Традационный китайский"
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
    @Deprecated("Legacy read-only enum entry. Production translation pipeline must emit NLLB_ONNX or NONE")
    DICTIONARY_PROTOTYPE,
    CUSTOM_GLOSSARY,
    TEST_FAKE,
    NONE
}

enum class TranslationError {
    MODEL_NOT_INSTALLED,
    MODEL_CORRUPTED,
    TOKENIZER_NOT_FOUND,
    TOKENIZER_INCOMPATIBLE,
    MODEL_LOAD_FAILED,
    TOKENIZATION_FAILED,
    ENCODER_FAILED,
    DECODER_FAILED,
    DETOKENIZATION_FAILED,
    UNSUPPORTED_LANGUAGE_PAIR,
    SEQUENCE_TOO_LONG,
    OUT_OF_MEMORY,
    ONLINE_API_UNAVAILABLE,
    PRIVACY_MODE_BLOCKED_FALLBACK,
    API_KEY_MISSING;

    fun getLocalizedMessage(): String = when (this) {
        MODEL_NOT_INSTALLED -> "Локальная модель перевода не установлена."
        MODEL_CORRUPTED -> "Файл локальной модели повреждён."
        TOKENIZER_NOT_FOUND -> "Файл токенизатора модели не найден."
        TOKENIZER_INCOMPATIBLE -> "Токенизатор несовместим с версией модели."
        MODEL_LOAD_FAILED -> "Не удалось загрузить нейросетевую модель ONNX."
        TOKENIZATION_FAILED -> "Ошибка токенизации исходного текста."
        ENCODER_FAILED -> "Ошибка выполнения Encoder трансформера."
        DECODER_FAILED -> "Ошибка выполнения Decoder трансформера."
        DETOKENIZATION_FAILED -> "Ошибка детокенизации выходных токенов."
        UNSUPPORTED_LANGUAGE_PAIR -> "Неподдерживаемая языковая пара."
        SEQUENCE_TOO_LONG -> "Длина текста превышает допустимый лимит токенов."
        OUT_OF_MEMORY -> "Недостаточно оперативной памяти для загрузки модели."
        ONLINE_API_UNAVAILABLE -> "Облачный сервис перевода недоступен."
        PRIVACY_MODE_BLOCKED_FALLBACK -> "Переход в облачный режим заблокирован настройками приватности."
        API_KEY_MISSING -> "API-ключ для облачного перевода не настроен."
    }
}

data class TranslationDiagnostics(
    val requestedEngineMode: EngineMode = EngineMode.AUTO,
    val selectedBackend: TranslationBackend = TranslationBackend.NONE,
    val modelId: String? = null,
    val modelLoaded: Boolean = false,
    val tokenizerLoaded: Boolean = false,
    val sourceLanguageCode: String = "",
    val targetLanguageCode: String = "",
    val inputTokenCount: Int? = null,
    val outputTokenCount: Int? = null,
    val encoderExecuted: Boolean = false,
    val decoderExecuted: Boolean = false,
    val decoderSteps: Int? = null,
    val glossaryApplied: Boolean = false,
    val glossaryEntriesApplied: List<String> = emptyList(),
    val fallbackUsed: Boolean = false,
    val fallbackFrom: String? = null,
    val fallbackTo: String? = null,
    val fallbackReason: String? = null,
    val latencyMs: Long = 0L,
    val errorCode: String? = null
)

sealed interface TranslationResult {
    val translatedText: String
    val engineId: String
    val isOffline: Boolean
    val latencyMs: Long
    val diagnostics: TranslationDiagnostics

    data class Success(
        override val translatedText: String,
        override val engineId: String,
        override val isOffline: Boolean,
        override val latencyMs: Long,
        override val diagnostics: TranslationDiagnostics
    ) : TranslationResult

    data class Failure(
        val error: TranslationError,
        val userMessage: String = error.getLocalizedMessage(),
        override val engineId: String,
        override val isOffline: Boolean,
        override val latencyMs: Long,
        override val diagnostics: TranslationDiagnostics
    ) : TranslationResult {
        override val translatedText: String get() = ""
    }
}

data class AsrPartialResult(
    val text: String,
    val isFinal: Boolean,
    val confidence: Float? = null
)

@Serializable
data class BoundingBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

data class OcrBlock(
    val id: String,
    val text: String,
    val boundingBox: BoundingBox,
    val confidence: Float? = null,
    val detectedLanguage: Language? = null,
    val translatedText: String? = null
)

data class EngineTestResult(
    val isSuccess: Boolean,
    val message: String,
    val latencyMs: Long = 0
)

data class TtsRequest(
    val text: String,
    val language: Language,
    val speed: Float = 1.0f
)

data class PcmChunk(
    val data: ByteArray,
    val sampleRate: Int,
    val channels: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as PcmChunk
        return data.contentEquals(other.data) && sampleRate == other.sampleRate && channels == other.channels
    }

    override fun hashCode(): Int {
        var result = data.contentHashCode()
        result = 31 * result + sampleRate
        result = 31 * result + channels
        return result
    }
}
