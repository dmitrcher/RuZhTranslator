package com.example.ruzhtranslator.engine.ocr

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.BoundingBox
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MlKitRussianOcrEngine : OcrEngine {
    override val id: String = "mlkit-russian"
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override fun supports(language: Language): Boolean = language == Language.RUSSIAN

    override suspend fun recognize(bitmap: Bitmap, expectedLanguage: Language?): List<OcrBlock> {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val blocks = mutableListOf<OcrBlock>()
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val rect = line.boundingBox ?: continue
                            val bBox = BoundingBox(rect.left, rect.top, rect.right, rect.bottom)
                            blocks.add(
                                OcrBlock(
                                    id = UUID.randomUUID().toString(),
                                    text = line.text,
                                    boundingBox = bBox,
                                    confidence = 0.95f,
                                    detectedLanguage = Language.RUSSIAN
                                )
                            )
                        }
                    }
                    continuation.resume(blocks.sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left })))
                }
                .addOnFailureListener { e ->
                    continuation.resumeWithException(e)
                }
        }
    }

    override fun close() {
        try { recognizer.close() } catch (_: Exception) {}
    }
}

class MlKitChineseOcrEngine : OcrEngine {
    override val id: String = "mlkit-chinese"
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    override fun supports(language: Language): Boolean = language == Language.CHINESE_SIMPLIFIED || language == Language.CHINESE_TRADITIONAL

    override suspend fun recognize(bitmap: Bitmap, expectedLanguage: Language?): List<OcrBlock> {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val blocks = mutableListOf<OcrBlock>()
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val rect = line.boundingBox ?: continue
                            val bBox = BoundingBox(rect.left, rect.top, rect.right, rect.bottom)
                            blocks.add(
                                OcrBlock(
                                    id = UUID.randomUUID().toString(),
                                    text = line.text,
                                    boundingBox = bBox,
                                    confidence = 0.95f,
                                    detectedLanguage = Language.CHINESE_SIMPLIFIED
                                )
                            )
                        }
                    }
                    continuation.resume(blocks.sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left })))
                }
                .addOnFailureListener { e ->
                    continuation.resumeWithException(e)
                }
        }
    }

    override fun close() {
        try { recognizer.close() } catch (_: Exception) {}
    }
}
