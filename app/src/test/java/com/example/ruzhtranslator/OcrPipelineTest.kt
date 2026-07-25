package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.engine.ocr.geometry.*
import com.example.ruzhtranslator.engine.ocr.pipeline.*
import com.example.ruzhtranslator.service.overlay.layout.*
import com.example.ruzhtranslator.service.overlay.tracking.TextRegionTracker
import org.junit.Assert.*
import org.junit.Test

class OcrPipelineTest {

    @Test
    fun testGeometryRectIntersectionOverUnion() {
        val rect1 = GeometryRect(0f, 0f, 100f, 100f)
        val rect2 = GeometryRect(50f, 0f, 150f, 100f)

        val iou = rect1.intersectionOverUnion(rect2)
        // Intersection area = 50 * 100 = 5000. Union area = 10000 + 10000 - 5000 = 15000. IoU = 5000/15000 = 0.333...
        assertTrue(iou > 0.3f && iou < 0.35f)
    }

    @Test
    fun testGeometryQuadNormalization() {
        val quad = GeometryQuad(
            topLeft = GeometryPoint(100f, 200f),
            topRight = GeometryPoint(300f, 200f),
            bottomRight = GeometryPoint(300f, 400f),
            bottomLeft = GeometryPoint(100f, 400f)
        )

        val normalized = quad.toNormalized(1000, 1000)
        assertEquals(0.1f, normalized.topLeft.x, 0.001f)
        assertEquals(0.2f, normalized.topLeft.y, 0.001f)
        assertEquals(0.3f, normalized.topRight.x, 0.001f)
        assertEquals(0.4f, normalized.bottomRight.y, 0.001f)
    }

    @Test
    fun testMlKitGeometryMapperAngle() {
        val mapper = MlKitGeometryMapper()
        val quad = GeometryQuad(
            topLeft = GeometryPoint(0f, 0f),
            topRight = GeometryPoint(100f, 0f),
            bottomRight = GeometryPoint(100f, 50f),
            bottomLeft = GeometryPoint(0f, 50f)
        )

        val angle = mapper.calculateAngleDegrees(quad, 0f)
        assertEquals(0f, angle, 0.1f)
    }

    @Test
    fun testWritingDirectionDetectorHorizontal() {
        val detector = WritingDirectionDetector()
        val line = createSampleOcrLine("你好世界", 0f, 0f, 200f, 40f)

        val dir = detector.detect(line)
        assertEquals(WritingDirection.HORIZONTAL, dir)
    }

    @Test
    fun testWritingDirectionDetectorVertical() {
        val detector = WritingDirectionDetector()
        val line = createSampleOcrLine("你好", 0f, 0f, 40f, 200f)

        val dir = detector.detect(line)
        assertEquals(WritingDirection.VERTICAL, dir)
    }

    @Test
    fun testSemanticRegionBuilderGrouping() {
        val builder = SemanticRegionBuilder()
        val line1 = createSampleOcrLine("第一行文本", 100f, 100f, 300f, 140f)
        val line2 = createSampleOcrLine("第二行文本", 100f, 150f, 300f, 190f)

        val regions = builder.buildRegions(listOf(line1, line2), Language.CHINESE_SIMPLIFIED)
        assertEquals(1, regions.size)
        assertEquals(2, regions.first().sourceLines.size)
        assertEquals("第一行文本第二行文本", regions.first().sourceText)
    }

    @Test
    fun testTextRegionTrackerSmoothing() {
        val tracker = TextRegionTracker(smoothingFactor = 0.5f)

        val region1 = createSampleRenderRegion("r1", 100f, 100f, 200f, 200f)
        val tracked1 = tracker.updateTracks(listOf(region1))
        assertEquals(1, tracked1.size)

        // Second frame slightly moved
        val region2 = createSampleRenderRegion("r1", 110f, 100f, 210f, 200f)
        val tracked2 = tracker.updateTracks(listOf(region2))

        assertEquals(1, tracked2.size)
        // Smoothed X left = 100 * 0.5 + 110 * 0.5 = 105
        assertEquals(105f, tracked2.first().targetBounds.left, 0.1f)
    }

    private fun createSampleOcrLine(text: String, left: Float, top: Float, right: Float, bottom: Float): OcrLine {
        val quad = GeometryQuad(
            topLeft = GeometryPoint(left, top),
            topRight = GeometryPoint(right, top),
            bottomRight = GeometryPoint(right, bottom),
            bottomLeft = GeometryPoint(left, bottom)
        )
        val bounds = GeometryRect(left, top, right, bottom)
        val elem = OcrElement(text, quad, quad, 0.95f)

        return OcrLine(
            id = "test_${left.toInt()}_${top.toInt()}",
            originalBlockIndex = 0,
            originalLineIndex = 0,
            text = text,
            polygon = quad,
            normalizedPolygon = quad,
            axisAlignedBounds = bounds,
            normalizedBounds = bounds,
            angleDegrees = 0f,
            confidence = 0.95f,
            elements = listOf(elem),
            writingDirection = WritingDirection.UNKNOWN,
            sourceImageWidth = 1000,
            sourceImageHeight = 1000
        )
    }

    private fun createSampleRenderRegion(id: String, left: Float, top: Float, right: Float, bottom: Float): RenderRegion {
        val bounds = GeometryRect(left, top, right, bottom)
        val quad = GeometryQuad(
            topLeft = GeometryPoint(left, top),
            topRight = GeometryPoint(right, top),
            bottomRight = GeometryPoint(right, bottom),
            bottomLeft = GeometryPoint(left, bottom)
        )
        return RenderRegion(
            id = id,
            sourceRegionId = id,
            sourceText = "Test",
            translatedText = "Тест",
            targetPolygon = quad,
            targetBounds = bounds,
            angleDegrees = 0f,
            mode = RenderMode.EXACT_REPLACEMENT,
            textSizePx = 24f,
            lineCount = 1
        )
    }
}
