package com.example.ruzhtranslator.engine.ocr.geometry

enum class WritingDirection {
    HORIZONTAL,
    VERTICAL,
    UNKNOWN
}

data class OcrSymbol(
    val text: String,
    val polygon: GeometryQuad,
    val normalizedPolygon: GeometryQuad,
    val confidence: Float?
)

data class OcrElement(
    val text: String,
    val polygon: GeometryQuad,
    val normalizedPolygon: GeometryQuad,
    val confidence: Float?,
    val symbols: List<OcrSymbol> = emptyList()
)

data class OcrLine(
    val id: String,
    val originalBlockIndex: Int,
    val originalLineIndex: Int,
    val text: String,
    val polygon: GeometryQuad,
    val normalizedPolygon: GeometryQuad,
    val axisAlignedBounds: GeometryRect,
    val normalizedBounds: GeometryRect,
    val angleDegrees: Float,
    val confidence: Float?,
    val elements: List<OcrElement>,
    val writingDirection: WritingDirection,
    val sourceImageWidth: Int,
    val sourceImageHeight: Int
)

data class FrameGeometry(
    val frameId: Long,
    val timestampMs: Long,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val displayWidth: Int,
    val displayHeight: Int,
    val overlayWidth: Int,
    val overlayHeight: Int,
    val rotationDegrees: Int = 0,
    val cropLeft: Int = 0,
    val cropTop: Int = 0,
    val cropRight: Int = sourceWidth,
    val cropBottom: Int = sourceHeight,
    val statusBarInsetTop: Int = 0,
    val navigationBarInsetBottom: Int = 0,
    val displayCutoutInsetLeft: Int = 0,
    val displayCutoutInsetTop: Int = 0,
    val displayCutoutInsetRight: Int = 0,
    val displayCutoutInsetBottom: Int = 0
)
