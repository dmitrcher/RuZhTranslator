package com.example.ruzhtranslator

import com.example.ruzhtranslator.engine.tts.AudioArtifacts
import com.example.ruzhtranslator.engine.tts.GeneratedAudio
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

/**
 * Extended unit tests for [AudioArtifacts.analyze].
 *
 * Covers fatal / non-fatal detection paths:
 * - NaN samples counted correctly
 * - Infinity samples counted correctly
 * - All-zero samples counted correctly
 * - RMS calculation verified against hand-computed value
 * - Duration (seconds) matches sample count / sample rate
 */
class AudioArtifactsExtTest {

    @Test
    fun analyze_nanSample_detectedInNanCount() {
        val samples = floatArrayOf(0.1f, Float.NaN, 0.3f)
        val audio = GeneratedAudio(samples = samples, sampleRate = 22050)
        val stats = AudioArtifacts.analyze(audio)
        assertEquals("NaN sample must be counted", 1, stats.nanCount)
    }

    @Test
    fun analyze_infinitySamples_detectedInInfinityCount() {
        val samples = floatArrayOf(Float.POSITIVE_INFINITY, 0.2f, Float.NEGATIVE_INFINITY)
        val audio = GeneratedAudio(samples = samples, sampleRate = 22050)
        val stats = AudioArtifacts.analyze(audio)
        assertEquals("Both +Inf and -Inf must be counted", 2, stats.infinityCount)
    }

    @Test
    fun analyze_allZeroSamples_zeroCountEqualsTotal() {
        val count = 100
        val samples = FloatArray(count) { 0f }
        val audio = GeneratedAudio(samples = samples, sampleRate = 22050)
        val stats = AudioArtifacts.analyze(audio)
        assertEquals("All zeros must be reflected in zeroCount", count, stats.zeroCount)
    }

    @Test
    fun analyze_rms_matchesHandComputedValue() {
        // RMS = sqrt(mean(x^2))
        // samples: [1, 2, 3] → mean of squares = (1+4+9)/3 = 14/3 ≈ 4.6667 → rms ≈ 2.160
        val samples = floatArrayOf(1f, 2f, 3f)
        val audio = GeneratedAudio(samples = samples, sampleRate = 22050)
        val stats = AudioArtifacts.analyze(audio)
        val expected = sqrt((1f * 1f + 2f * 2f + 3f * 3f) / 3f).toDouble()
        assertEquals("RMS must match hand-computed value", expected, stats.rms, 0.001)
    }

    @Test
    fun analyze_durationSeconds_matchesSampleCountOverSampleRate() {
        val sampleRate = 16000
        val sampleCount = 32000  // 2.0 seconds
        val samples = FloatArray(sampleCount) { 0.5f }
        val audio = GeneratedAudio(samples = samples, sampleRate = sampleRate)
        val stats = AudioArtifacts.analyze(audio)
        val expected = sampleCount.toDouble() / sampleRate.toDouble()
        assertEquals("Duration must equal samples/sampleRate", expected, stats.durationSeconds, 0.0001)
    }

    @Test
    fun analyze_singleSample_doesNotCrash() {
        val samples = floatArrayOf(0.42f)
        val audio = GeneratedAudio(samples = samples, sampleRate = 44100)
        val stats = AudioArtifacts.analyze(audio)
        assertEquals(0.42f, stats.maximum, 0.001f)
        assertEquals(0.42f, stats.minimum, 0.001f)
        assertEquals(0, stats.nanCount)
        assertEquals(0, stats.infinityCount)
    }

    @Test
    fun analyze_mixedNanAndNormal_nanCountIsCorrect() {
        val samples = floatArrayOf(0.1f, Float.NaN, Float.NaN, 0.5f)
        val audio = GeneratedAudio(samples = samples, sampleRate = 22050)
        val stats = AudioArtifacts.analyze(audio)
        assertEquals(2, stats.nanCount)
    }
}
