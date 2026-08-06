package com.example.ruzhtranslator

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ruzhtranslator.engine.asr.VoiceActivityDetector
import com.example.ruzhtranslator.engine.ocr.pipeline.SceneChangeDetector
import com.example.ruzhtranslator.engine.translation.onnx.LengthBucket
import com.example.ruzhtranslator.engine.translation.pipeline.ProtectedSpans
import com.example.ruzhtranslator.engine.translation.pipeline.QualityEstimator
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DevicePipelineTest {

    @Test
    fun testDevice_protectedSpans_masksAndUnmasksTokens() {
        val original = "Перейдите на https://example.com для {var} и email user@domain.com"
        val protectedSpans = ProtectedSpans()
        val result = protectedSpans.mask(original)

        assertFalse("Masked text should not contain original URL", result.maskedText.contains("https://example.com"))
        assertTrue("Spans map should catch URL, placeholder and email", result.protectedSpans.size >= 3)

        val unmasked = protectedSpans.unmask(result.maskedText, result.protectedSpans)
        assertEquals(original, unmasked)
    }

    @Test
    fun testDevice_qualityEstimator_evaluatesTranslationQuality() {
        val text = "Заказ № 451569 принят"
        val goodTranslation = "订单 № 451569 已接受"

        val estimator = QualityEstimator()
        val assessment = estimator.assess(text, goodTranslation)
        assertTrue("Score should be high when numbers are preserved", assessment.score >= 0.7f)
    }

    @Test
    fun testDevice_lengthBucket_bucketsTokensCorrectly() {
        assertEquals(32, LengthBucket.selectBucket(10))
        assertEquals(64, LengthBucket.selectBucket(40))
        assertEquals(128, LengthBucket.selectBucket(100))
        assertEquals(512, LengthBucket.selectBucket(300))
    }

    @Test
    fun testDevice_vad_detectsVoiceInPcmBuffer() {
        val vad = VoiceActivityDetector()
        val silentBuffer = ByteArray(640) // 20ms of silence
        val isSpeech = vad.processChunk(silentBuffer, System.currentTimeMillis())
        assertFalse("Silent PCM buffer should not be classified as speech", isSpeech)
    }

    @Test
    fun testDevice_sceneChangeDetector_detectsStaticScreens() {
        val detector = SceneChangeDetector(diffThresholdRatio = 0.05f)
        val bmp1 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val bmp2 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)

        val changed1 = detector.hasSceneChanged(bmp1)
        assertTrue("First frame should count as scene change", changed1)

        val changed2 = detector.hasSceneChanged(bmp2)
        assertFalse("Identical frame should be detected as static screen", changed2)

        bmp1.recycle()
        bmp2.recycle()
    }
}
