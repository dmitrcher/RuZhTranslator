package com.example.ruzhtranslator.service.overlay.layout

import com.example.ruzhtranslator.engine.ocr.geometry.GeometryQuad
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryRect
import com.example.ruzhtranslator.engine.translation.TranslatedRegion

enum class RenderMode {
    EXACT_REPLACEMENT,
    ADAPTIVE_REPLACEMENT,
    EXPANDED_REPLACEMENT,
    CALLOUT_CARD,
    SUBTITLE
}

enum class RenderTextAlignment {
    LEFT,
    CENTER,
    RIGHT
}

enum class BackgroundStyle {
    TRANSPARENT,
    SOLID_COLOR,
    SIMPLE_GRADIENT,
    TRANSLUCENT_CARD
}

enum class ScreenTranslationDisplayMode {
    AUTO,
    REPLACE_TEXT,
    CARDS,
    SUBTITLES
}

data class RenderRegion(
    val id: String,
    val sourceRegionId: String,
    val sourceText: String,
    val translatedText: String,
    val targetPolygon: GeometryQuad,
    val targetBounds: GeometryRect,
    val angleDegrees: Float,
    val mode: RenderMode,
    val textSizePx: Float,
    val lineCount: Int,
    val textAlignment: RenderTextAlignment = RenderTextAlignment.LEFT,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.TRANSPARENT,
    val foregroundColor: Int = 0xFFFFD700.toInt(), // Bright Gold/Yellow
    val backgroundColor: Int = 0, // Color.TRANSPARENT
    val overflowed: Boolean = false,
    val layoutVersion: Long = System.currentTimeMillis()
)

data class RenderPreference(
    val displayMode: ScreenTranslationDisplayMode = ScreenTranslationDisplayMode.AUTO,
    val maximumHorizontalExpansionRatio: Float = 0.4f,
    val maximumVerticalExpansionRatio: Float = 0.4f
)

data class TranslationLayoutRequest(
    val region: TranslatedRegion,
    val overlayWidth: Int,
    val overlayHeight: Int,
    val occupiedRegions: List<GeometryRect> = emptyList(),
    val preferredFontScale: Float = 1.0f,
    val minimumReadableTextSizePx: Float = 22f,
    val maximumLines: Int = 10,
    val renderPreference: RenderPreference = RenderPreference()
)
