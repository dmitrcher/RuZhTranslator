package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.engine.tts.AudioArtifacts
import com.example.ruzhtranslator.engine.tts.GeneratedAudio
import com.example.ruzhtranslator.engine.tts.ModelSpecs
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for local ONNX TTS components (AudioArtifacts & ModelSpecs).
 */
class TtsEngineTest {

    @Test
    fun modelSpecs_piperAndMelo_haveCorrectParameters() {
        assertEquals("Piper", ModelSpecs.piper.label)
        assertEquals(22050, ModelSpecs.piper.sampleRate)
        assertEquals(63_149_192L, ModelSpecs.piper.modelBytes)
        assertEquals("75c9f1117d5e4a620a20cb665408adc0828699f4a7a2eb44a233f8c34096be04", ModelSpecs.piper.modelSha256)

        assertEquals("Melo", ModelSpecs.melo.label)
        assertEquals(44100, ModelSpecs.melo.sampleRate)
        assertEquals(170_429_550L, ModelSpecs.melo.modelBytes)
        assertEquals("bf30582eb1b012250a35b1a4a80e7dfbcf8485e7bb9de0d95efbbeef0e4ad86d", ModelSpecs.melo.modelSha256)
    }

    @Test
    fun audioArtifacts_analyze_validatesAudioStats() {
        val samples = floatArrayOf(0.1f, -0.2f, 0.3f, -0.4f, 0.5f)
        val audio = GeneratedAudio(samples = samples, sampleRate = 22050)

        val stats = AudioArtifacts.analyze(audio)

        assertEquals(-0.4f, stats.minimum, 0.001f)
        assertEquals(0.5f, stats.maximum, 0.001f)
        assertEquals(0, stats.nanCount)
        assertEquals(0, stats.infinityCount)
        assertEquals(0, stats.zeroCount)
        assertTrue(stats.rms > 0.0)
        assertEquals(5.0 / 22050.0, stats.durationSeconds, 0.0001)
    }

    @Test
    fun audioArtifacts_analyze_emptyAudio_returnsZeroStats() {
        val audio = GeneratedAudio(samples = floatArrayOf(), sampleRate = 22050)
        val stats = AudioArtifacts.analyze(audio)

        assertEquals(0f, stats.minimum, 0.001f)
        assertEquals(0f, stats.maximum, 0.001f)
        assertEquals(0.0, stats.durationSeconds, 0.0001)
    }
}
