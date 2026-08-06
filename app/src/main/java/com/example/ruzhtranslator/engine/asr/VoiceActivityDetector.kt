package com.example.ruzhtranslator.engine.asr

import java.util.ArrayDeque
import kotlin.math.sqrt

data class VadConfig(
    val startProbability: Float = 0.5f,
    val minSpeechMs: Int = 200,
    val endSilenceMs: Int = 500,
    val maxUtteranceMs: Int = 15000,
    val preRollMs: Int = 300
)

class VoiceActivityDetector(
    private val config: VadConfig = VadConfig(),
    private val sampleRate: Int = 16000
) {
    private val bytesPerMs = (sampleRate * 2) / 1000
    private val preRollMaxBytes = config.preRollMs * bytesPerMs
    private val preRollQueue = ArrayDeque<ByteArray>()
    private var currentPreRollBytes = 0

    private var isSpeechActive = false
    private var speechStartMs = 0L
    private var silenceStartMs = 0L

    fun processChunk(pcmChunk: ByteArray, timestampMs: Long): Boolean {
        // Calculate Root Mean Square (RMS) energy of 16-bit PCM chunk
        val rms = calculateRms(pcmChunk)
        val speechDetected = rms > 300.0f // Threshold for speech detection

        // Maintain pre-roll buffer
        preRollQueue.addLast(pcmChunk)
        currentPreRollBytes += pcmChunk.size
        while (currentPreRollBytes > preRollMaxBytes && preRollQueue.isNotEmpty()) {
            val removed = preRollQueue.removeFirst()
            currentPreRollBytes -= removed.size
        }

        if (speechDetected) {
            if (!isSpeechActive) {
                isSpeechActive = true
                speechStartMs = timestampMs
            }
            silenceStartMs = 0L
        } else if (isSpeechActive) {
            if (silenceStartMs == 0L) {
                silenceStartMs = timestampMs
            }
        }

        return isSpeechActive
    }

    fun getPreRollData(): ByteArray {
        val totalBytes = preRollQueue.sumOf { it.size }
        val result = ByteArray(totalBytes)
        var offset = 0
        for (chunk in preRollQueue) {
            System.arraycopy(chunk, 0, result, offset, chunk.size)
            offset += chunk.size
        }
        return result
    }

    fun reset() {
        preRollQueue.clear()
        currentPreRollBytes = 0
        isSpeechActive = false
        speechStartMs = 0L
        silenceStartMs = 0L
    }

    private fun calculateRms(pcmChunk: ByteArray): Float {
        if (pcmChunk.size < 2) return 0.0f
        var sum = 0.0
        val numSamples = pcmChunk.size / 2
        for (i in 0 until numSamples) {
            val sample = (pcmChunk[i * 2].toInt() and 0xFF) or (pcmChunk[i * 2 + 1].toInt() shl 8)
            val shortSample = sample.toShort()
            sum += (shortSample * shortSample).toDouble()
        }
        return sqrt(sum / numSamples).toFloat()
    }
}
