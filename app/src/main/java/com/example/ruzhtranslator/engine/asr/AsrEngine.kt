package com.example.ruzhtranslator.engine.asr

import com.example.ruzhtranslator.core.model.AsrPartialResult
import com.example.ruzhtranslator.core.model.Language
import kotlinx.coroutines.flow.Flow

interface AsrEngine {
    val id: String
    val language: Language

    suspend fun prepare(): Result<Unit>

    fun recognize(
        audioFrames: Flow<ByteArray>,
        isPushToTalk: Boolean = false
    ): Flow<AsrPartialResult>

    suspend fun stop()
    fun release()
}
