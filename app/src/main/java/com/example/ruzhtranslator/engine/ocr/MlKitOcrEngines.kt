package com.example.ruzhtranslator.engine.ocr

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.BoundingBox
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock
import com.example.ruzhtranslator.engine.ocr.geometry.*
import com.example.ruzhtranslator.engine.ocr.pipeline.MlKitGeometryMapper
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
    private val mapper = MlKitGeometryMapper()
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override fun supports(language: Language): Boolean = language == Language.RUSSIAN

    override suspend fun recognize(bitmap: Bitmap, expectedLanguage: Language?): List<OcrBlock> {
        val lines = recognizeLines(bitmap, expectedLanguage)
        return lines.map { line ->
            OcrBlock(
                id = line.id,
                text = line.text,
                boundingBox = BoundingBox(
                    line.axisAlignedBounds.left.toInt(),
                    line.axisAlignedBounds.top.toInt(),
                    line.axisAlignedBounds.right.toInt(),
                    line.axisAlignedBounds.bottom.toInt()
                ),
                confidence = line.confidence ?: 0.95f,
                detectedLanguage = Language.RUSSIAN
            )
        }
    }

    override suspend fun recognizeLines(bitmap: Bitmap, expectedLanguage: Language?): List<OcrLine> {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val imgWidth = bitmap.width
        val imgHeight = bitmap.height

        return suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val ocrLines = mutableListOf<OcrLine>()
                    visionText.textBlocks.forEachIndexed { blockIndex, block ->
                        block.lines.forEachIndexed { lineIndex, line ->
                            val quad = mapper.mapPointsToQuad(line.cornerPoints, line.boundingBox)
                            val normQuad = quad.toNormalized(imgWidth, imgHeight)
                            val axisBounds = quad.axisAlignedBounds()
                            val normBounds = axisBounds.toNormalized(imgWidth, imgHeight)
                            val angle = mapper.calculateAngleDegrees(quad, line.angle)
                            val lineId = mapper.generateStableLineId(line.text, quad, blockIndex, lineIndex)

                            val elements = line.elements.map { elem ->
                                val elemQuad = mapper.mapPointsToQuad(elem.cornerPoints, elem.boundingBox)
                                val elemNorm = elemQuad.toNormalized(imgWidth, imgHeight)

                                val symbols = elem.symbols.map { sym ->
                                    val symQuad = mapper.mapPointsToQuad(sym.cornerPoints, sym.boundingBox)
                                    val symNorm = symQuad.toNormalized(imgWidth, imgHeight)
                                    OcrSymbol(
                                        text = sym.text,
                                        polygon = symQuad,
                                        normalizedPolygon = symNorm,
                                        confidence = sym.confidence
                                    )
                                }

                                OcrElement(
                                    text = elem.text,
                                    polygon = elemQuad,
                                    normalizedPolygon = elemNorm,
                                    confidence = elem.confidence,
                                    symbols = symbols
                                )
                            }

                            ocrLines.add(
                                OcrLine(
                                    id = lineId,
                                    originalBlockIndex = blockIndex,
                                    originalLineIndex = lineIndex,
                                    text = line.text,
                                    polygon = quad,
                                    normalizedPolygon = normQuad,
                                    axisAlignedBounds = axisBounds,
                                    normalizedBounds = normBounds,
                                    angleDegrees = angle,
                                    confidence = line.confidence ?: 0.95f,
                                    elements = elements,
                                    writingDirection = WritingDirection.UNKNOWN,
                                    sourceImageWidth = imgWidth,
                                    sourceImageHeight = imgHeight
                                )
                            )
                        }
                    }
                    continuation.resume(ocrLines)
                }
                .addOnFailureListener { e ->
                    continuation.resumeWithException(e)
                }
        }
    }

    private fun GeometryRect.toNormalized(w: Int, h: Int): GeometryRect {
        if (w <= 0 || h <= 0) return this
        return GeometryRect(left / w, top / h, right / w, bottom / h)
    }

    override fun close() {
        try { recognizer.close() } catch (_: Exception) {}
    }
}

class MlKitChineseOcrEngine : OcrEngine {
    override val id: String = "mlkit-chinese"
    private val mapper = MlKitGeometryMapper()
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    override fun supports(language: Language): Boolean = language == Language.CHINESE_SIMPLIFIED || language == Language.CHINESE_TRADITIONAL

    override suspend fun recognize(bitmap: Bitmap, expectedLanguage: Language?): List<OcrBlock> {
        val lines = recognizeLines(bitmap, expectedLanguage)
        return lines.map { line ->
            OcrBlock(
                id = line.id,
                text = line.text,
                boundingBox = BoundingBox(
                    line.axisAlignedBounds.left.toInt(),
                    line.axisAlignedBounds.top.toInt(),
                    line.axisAlignedBounds.right.toInt(),
                    line.axisAlignedBounds.bottom.toInt()
                ),
                confidence = line.confidence ?: 0.95f,
                detectedLanguage = Language.CHINESE_SIMPLIFIED
            )
        }
    }

    override suspend fun recognizeLines(bitmap: Bitmap, expectedLanguage: Language?): List<OcrLine> {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val imgWidth = bitmap.width
        val imgHeight = bitmap.height

        return suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val ocrLines = mutableListOf<OcrLine>()
                    visionText.textBlocks.forEachIndexed { blockIndex, block ->
                        block.lines.forEachIndexed { lineIndex, line ->
                            val quad = mapper.mapPointsToQuad(line.cornerPoints, line.boundingBox)
                            val normQuad = quad.toNormalized(imgWidth, imgHeight)
                            val axisBounds = quad.axisAlignedBounds()
                            val normBounds = axisBounds.toNormalized(imgWidth, imgHeight)
                            val angle = mapper.calculateAngleDegrees(quad, line.angle)
                            val lineId = mapper.generateStableLineId(line.text, quad, blockIndex, lineIndex)

                            val elements = line.elements.map { elem ->
                                val elemQuad = mapper.mapPointsToQuad(elem.cornerPoints, elem.boundingBox)
                                val elemNorm = elemQuad.toNormalized(imgWidth, imgHeight)

                                val symbols = elem.symbols.map { sym ->
                                    val symQuad = mapper.mapPointsToQuad(sym.cornerPoints, sym.boundingBox)
                                    val symNorm = symQuad.toNormalized(imgWidth, imgHeight)
                                    OcrSymbol(
                                        text = sym.text,
                                        polygon = symQuad,
                                        normalizedPolygon = symNorm,
                                        confidence = sym.confidence
                                    )
                                }

                                OcrElement(
                                    text = elem.text,
                                    polygon = elemQuad,
                                    normalizedPolygon = elemNorm,
                                    confidence = elem.confidence,
                                    symbols = symbols
                                )
                            }

                            ocrLines.add(
                                OcrLine(
                                    id = lineId,
                                    originalBlockIndex = blockIndex,
                                    originalLineIndex = lineIndex,
                                    text = line.text,
                                    polygon = quad,
                                    normalizedPolygon = normQuad,
                                    axisAlignedBounds = axisBounds,
                                    normalizedBounds = normBounds,
                                    angleDegrees = angle,
                                    confidence = line.confidence ?: 0.95f,
                                    elements = elements,
                                    writingDirection = WritingDirection.UNKNOWN,
                                    sourceImageWidth = imgWidth,
                                    sourceImageHeight = imgHeight
                                )
                            )
                        }
                    }
                    continuation.resume(ocrLines)
                }
                .addOnFailureListener { e ->
                    continuation.resumeWithException(e)
                }
        }
    }

    private fun GeometryRect.toNormalized(w: Int, h: Int): GeometryRect {
        if (w <= 0 || h <= 0) return this
        return GeometryRect(left / w, top / h, right / w, bottom / h)
    }

    override fun close() {
        try { recognizer.close() } catch (_: Exception) {}
    }
}
