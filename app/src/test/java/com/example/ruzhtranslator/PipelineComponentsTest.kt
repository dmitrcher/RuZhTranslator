package com.example.ruzhtranslator

import com.example.ruzhtranslator.engine.asr.VadConfig
import com.example.ruzhtranslator.engine.asr.VoiceActivityDetector
import com.example.ruzhtranslator.engine.translation.backend.DeviceHardwareProfile
import com.example.ruzhtranslator.engine.translation.backend.RuntimeBackend
import com.example.ruzhtranslator.engine.translation.backend.RuntimeBackendSelector
import com.example.ruzhtranslator.engine.translation.onnx.DecodingProfile
import com.example.ruzhtranslator.engine.translation.onnx.LengthBucket
import com.example.ruzhtranslator.engine.translation.pipeline.ProtectedSpans
import com.example.ruzhtranslator.engine.translation.pipeline.QualityEstimator
import com.example.ruzhtranslator.engine.translation.pipeline.QualityViolation
import org.junit.Assert.*
import org.junit.Test

class PipelineComponentsTest {

    @Test
    fun protectedSpans_masksAndUnmasksUrlsAndVariables() {
        val protectedSpans = ProtectedSpans()
        val original = "Посети https://example.com/api и переведи {variable_name}"

        val maskedResult = protectedSpans.mask(original)
        assertFalse(maskedResult.maskedText.contains("https://example.com/api"))
        assertFalse(maskedResult.maskedText.contains("{variable_name}"))
        assertEquals(2, maskedResult.protectedSpans.size)

        val restored = protectedSpans.unmask(maskedResult.maskedText, maskedResult.protectedSpans)
        assertEquals(original, restored)
    }

    @Test
    fun qualityEstimator_detectsNumberMismatch() {
        val estimator = QualityEstimator()
        val assessment = estimator.assess("Цена 100 рублей", "价格 200 人民币")

        assertTrue(assessment.violations.contains(QualityViolation.NUMBER_MISMATCH))
        assertTrue(assessment.score < 1.0f)
    }

    @Test
    fun lengthBucket_selectsMinimalFittingSize() {
        assertEquals(32, LengthBucket.selectBucket(10))
        assertEquals(64, LengthBucket.selectBucket(50))
        assertEquals(128, LengthBucket.selectBucket(100))
        assertEquals(256, LengthBucket.selectBucket(200))
        assertEquals(512, LengthBucket.selectBucket(1000))
    }

    @Test
    fun runtimeBackendSelector_selectsHardwareAcceleratedBackend() {
        val qualcommProfile = DeviceHardwareProfile(manufacturer = "Xiaomi", model = "21121210G", sdkInt = 33, isQualcommSoC = true)
        val selector = RuntimeBackendSelector(qualcommProfile)

        assertEquals(RuntimeBackend.QNN_HTP, selector.selectOptimalBackend())

        selector.reportFallbackToCpu()
        assertEquals(RuntimeBackend.CPU, selector.getSelectedBackend())
    }

    @Test
    fun voiceActivityDetector_maintainsPreRollBuffer() {
        val vad = VoiceActivityDetector(VadConfig(preRollMs = 300), sampleRate = 16000)
        val dummyChunk = ByteArray(640) // 20ms at 16kHz 16-bit PCM

        vad.processChunk(dummyChunk, timestampMs = 100)
        val preRoll = vad.getPreRollData()

        assertEquals(640, preRoll.size)
    }
}
