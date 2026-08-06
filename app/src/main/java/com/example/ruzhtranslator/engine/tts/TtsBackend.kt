package com.example.ruzhtranslator.engine.tts

interface TtsBackend {
    suspend fun initialize()
    suspend fun synthesize(text: String): GeneratedAudio
    fun cancel()
    fun release()
}

data class GeneratedAudio(
    val samples: FloatArray,
    val sampleRate: Int,
)
