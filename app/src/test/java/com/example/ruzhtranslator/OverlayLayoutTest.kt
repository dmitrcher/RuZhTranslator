package com.example.ruzhtranslator

import com.example.ruzhtranslator.engine.ocr.geometry.GeometryPoint
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryQuad
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryRect
import com.example.ruzhtranslator.service.overlay.layout.BackgroundColorSampler
import com.example.ruzhtranslator.service.overlay.layout.OverlayDensityEvaluator
import com.example.ruzhtranslator.service.overlay.layout.RenderRegion
import com.example.ruzhtranslator.service.overlay.layout.TextContrastResolver
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for overlay layout utility classes.
 *
 * Covers:
 * - [OverlayDensityEvaluator]: empty, under-threshold, over-threshold, >15 regions, zero dimensions
 * - [TextContrastResolver]: high luminance → BLACK, low luminance → Gold, transparent → Gold
 * - [BackgroundColorSampler]: null bitmap → TRANSPARENT
 */
class OverlayLayoutTest {

    private lateinit var densityEvaluator: OverlayDensityEvaluator
    private lateinit var contrastResolver: TextContrastResolver
    private lateinit var colorSampler: BackgroundColorSampler

    @Before
    fun setup() {
        densityEvaluator = OverlayDensityEvaluator()
        contrastResolver = TextContrastResolver()
        colorSampler = BackgroundColorSampler()
    }

    // ─── Helper to create a minimal RenderRegion with known area ─────────────

    private fun regionWithBounds(left: Float, top: Float, right: Float, bottom: Float): RenderRegion {
        val bounds = GeometryRect(left, top, right, bottom)
        val quad = GeometryQuad(
            topLeft = GeometryPoint(left, top),
            topRight = GeometryPoint(right, top),
            bottomRight = GeometryPoint(right, bottom),
            bottomLeft = GeometryPoint(left, bottom)
        )
        return RenderRegion(
            id = "test_${left}_${top}",
            sourceRegionId = "src",
            sourceText = "text",
            translatedText = "перевод",
            targetPolygon = quad,
            targetBounds = bounds,
            angleDegrees = 0f,
            mode = com.example.ruzhtranslator.service.overlay.layout.RenderMode.EXACT_REPLACEMENT,
            textSizePx = 20f,
            lineCount = 1,
            backgroundStyle = com.example.ruzhtranslator.service.overlay.layout.BackgroundStyle.TRANSPARENT,
            foregroundColor = 0xFFFFFFFF.toInt()
        )
    }

    // ─── OverlayDensityEvaluator ─────────────────────────────────────────────

    @Test
    fun densityEvaluator_emptyRegions_notOvercrowded() {
        val result = densityEvaluator.isOvercrowded(emptyList(), overlayWidth = 1080, overlayHeight = 1920)
        assertFalse("Empty region list should not be overcrowded", result)
    }

    @Test
    fun densityEvaluator_moreThan15Regions_isOvercrowded() {
        val regions = (1..16).map { i ->
            regionWithBounds(i * 10f, 0f, i * 10f + 5f, 5f)
        }
        val result = densityEvaluator.isOvercrowded(regions, overlayWidth = 1080, overlayHeight = 1920)
        assertTrue("More than 15 regions should always be overcrowded", result)
    }

    @Test
    fun densityEvaluator_areaBelow45Percent_notOvercrowded() {
        // 3 regions each 100×100 = 30,000 total area
        // Overlay 1080×1920 = 2,073,600 area → ratio ≈ 0.014 < 0.45
        val regions = listOf(
            regionWithBounds(0f, 0f, 100f, 100f),
            regionWithBounds(200f, 0f, 300f, 100f),
            regionWithBounds(400f, 0f, 500f, 100f)
        )
        val result = densityEvaluator.isOvercrowded(regions, overlayWidth = 1080, overlayHeight = 1920)
        assertFalse("Small combined area should not be overcrowded", result)
    }

    @Test
    fun densityEvaluator_areaExceeds45Percent_isOvercrowded() {
        // 1 region that is 600×600 = 360,000 area
        // Overlay 1000×700 = 700,000 area → ratio = 0.514 > 0.45
        val regions = listOf(regionWithBounds(0f, 0f, 600f, 600f))
        val result = densityEvaluator.isOvercrowded(regions, overlayWidth = 1000, overlayHeight = 700)
        assertTrue("Area > 45% of overlay should be overcrowded", result)
    }

    @Test
    fun densityEvaluator_zeroDimensionOverlay_notOvercrowded() {
        // Zero-dimension overlay: area calc guard should return false
        val regions = listOf(regionWithBounds(0f, 0f, 100f, 100f))
        val result = densityEvaluator.isOvercrowded(regions, overlayWidth = 0, overlayHeight = 0)
        assertFalse("Zero-dimension overlay must not crash and return false", result)
    }

    // ─── TextContrastResolver ─────────────────────────────────────────────────
    // TextContrastResolver uses bit-mask arithmetic (no Android Color API), so
    // tests also use raw hex constants to stay JVM-compatible.
    // colorGold = 0xFFFFD700, colorBlack = 0xFF000000, colorTransparent = 0x00000000

    private val colorGold: Int = 0xFFFFD700.toInt()
    private val colorBlack: Int = 0xFF000000.toInt()
    private val colorWhite: Int = 0xFFFFFFFF.toInt()
    private val colorTransparent: Int = 0x00000000
    private val colorLightGray: Int = 0xFFC8C8C8.toInt()  // RGB(200,200,200)
    private val colorDarkBlue: Int = 0xFF00008B.toInt()    // RGB(0,0,139)

    @Test
    fun contrastResolver_highLuminanceBackground_returnsBlack() {
        // White: R=255,G=255,B=255 → luminance ≈ 1.0 > 0.5
        val result = contrastResolver.calculateContrastingTextColor(colorWhite)
        assertEquals("High luminance must produce BLACK text", colorBlack, result)
    }

    @Test
    fun contrastResolver_lowLuminanceBackground_returnsGold() {
        // Black: R=0,G=0,B=0 → luminance = 0.0 < 0.5
        val result = contrastResolver.calculateContrastingTextColor(0xFF000000.toInt())
        assertEquals("Low luminance must produce Gold text", colorGold, result)
    }

    @Test
    fun contrastResolver_transparentBackground_returnsGold() {
        val result = contrastResolver.calculateContrastingTextColor(colorTransparent)
        assertEquals("Transparent background must produce Gold text (default)", colorGold, result)
    }

    @Test
    fun contrastResolver_lightGrayBackground_returnsBlack() {
        // Light gray: R=200,G=200,B=200 → luminance ≈ 0.61 > 0.5
        val result = contrastResolver.calculateContrastingTextColor(colorLightGray)
        assertEquals("Light gray must produce BLACK text", colorBlack, result)
    }

    @Test
    fun contrastResolver_darkBlueBackground_returnsGold() {
        // Dark blue: R=0,G=0,B=139 → luminance ≈ 0.039 < 0.5
        val result = contrastResolver.calculateContrastingTextColor(colorDarkBlue)
        assertEquals("Dark blue must produce Gold text", colorGold, result)
    }

    // ─── BackgroundColorSampler ───────────────────────────────────────────────

    @Test
    fun colorSampler_nullBitmap_returnsTransparent() {
        val bounds = GeometryRect(0f, 0f, 100f, 100f)
        val result = colorSampler.sampleColor(null, bounds)
        assertEquals("Null bitmap must return TRANSPARENT", colorTransparent, result)
    }
}
