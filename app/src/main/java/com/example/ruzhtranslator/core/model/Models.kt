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

data class TranslationResult(
    val translatedText: String,
    val engineId: String,
    val isOffline: Boolean,
    val latencyMs: Long
)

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
