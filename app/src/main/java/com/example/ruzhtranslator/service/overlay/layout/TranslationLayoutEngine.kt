package com.example.ruzhtranslator.service.overlay.layout

import com.example.ruzhtranslator.engine.ocr.geometry.*
import com.example.ruzhtranslator.engine.translation.TranslatedRegion
import kotlin.math.max
import kotlin.math.min

class TranslationLayoutEngine(
    private val textSizeFitter: TextSizeFitter = TextSizeFitter(),
    private val metricsEstimator: SourceTextMetricsEstimator = SourceTextMetricsEstimator()
) {

    fun layout(request: TranslationLayoutRequest): RenderRegion {
        val region = request.region
        val sourceRegion = region.sourceRegion
        val origBounds = sourceRegion.bounds
        val angle = sourceRegion.angleDegrees

        val estFontHeight = metricsEstimator.estimateFontHeightPx(sourceRegion.sourceLines)
        val preferredSize = max(request.minimumReadableTextSizePx, estFontHeight * request.preferredFontScale)

        // Forced user display mode overrides
        when (request.renderPreference.displayMode) {
            ScreenTranslationDisplayMode.SUBTITLES -> return layoutSubtitle(region, request)
            ScreenTranslationDisplayMode.CARDS -> return layoutCalloutCard(region, request, estFontHeight)
            else -> {}
        }

        // Step 1: Exact Replacement
        val step1Result = textSizeFitter.findLargestFittingSize(
            text = region.translatedText,
            widthPx = origBounds.width,
            heightPx = origBounds.height,
            minimumSizePx = request.minimumReadableTextSizePx,
            maximumSizePx = preferredSize,
            maximumLines = max(1, sourceRegion.sourceLines.size)
        )

        if (!step1Result.overflowed) {
            return RenderRegion(
                id = "rr_${region.regionId}",
                sourceRegionId = region.regionId,
                sourceText = sourceRegion.sourceText,
                translatedText = region.translatedText,
                targetPolygon = sourceRegion.polygon,
                targetBounds = origBounds,
                angleDegrees = angle,
                mode = RenderMode.EXACT_REPLACEMENT,
                textSizePx = step1Result.fittedTextSizePx,
                lineCount = step1Result.lineCount,
                backgroundStyle = BackgroundStyle.TRANSPARENT,
                foregroundColor = 0xFFFFD700.toInt()
            )
        }

        // Step 2: Adaptive Replacement
        val step2Result = textSizeFitter.findLargestFittingSize(
            text = region.translatedText,
            widthPx = origBounds.width,
            heightPx = origBounds.height * 1.25f,
            minimumSizePx = request.minimumReadableTextSizePx * 0.9f,
            maximumSizePx = preferredSize,
            maximumLines = request.maximumLines
        )

        if (!step2Result.overflowed) {
            return RenderRegion(
                id = "rr_${region.regionId}",
                sourceRegionId = region.regionId,
                sourceText = sourceRegion.sourceText,
                translatedText = region.translatedText,
                targetPolygon = sourceRegion.polygon,
                targetBounds = origBounds,
                angleDegrees = angle,
                mode = RenderMode.ADAPTIVE_REPLACEMENT,
                textSizePx = step2Result.fittedTextSizePx,
                lineCount = step2Result.lineCount,
                backgroundStyle = BackgroundStyle.TRANSPARENT,
                foregroundColor = 0xFFFFD700.toInt()
            )
        }

        // Step 3: Expanded Replacement
        val maxExpH = request.renderPreference.maximumHorizontalExpansionRatio
        val maxExpV = request.renderPreference.maximumVerticalExpansionRatio
        val expandedBounds = origBounds.expand(
            horizontal = origBounds.width * maxExpH,
            vertical = origBounds.height * maxExpV
        ).clampTo(GeometryRect(0f, 0f, request.overlayWidth.toFloat(), request.overlayHeight.toFloat()))

        val step3Result = textSizeFitter.findLargestFittingSize(
            text = region.translatedText,
            widthPx = expandedBounds.width,
            heightPx = expandedBounds.height,
            minimumSizePx = request.minimumReadableTextSizePx * 0.85f,
            maximumSizePx = preferredSize,
            maximumLines = request.maximumLines
        )

        if (!step3Result.overflowed) {
            val expQuad = GeometryQuad(
                topLeft = GeometryPoint(expandedBounds.left, expandedBounds.top),
                topRight = GeometryPoint(expandedBounds.right, expandedBounds.top),
                bottomRight = GeometryPoint(expandedBounds.right, expandedBounds.bottom),
                bottomLeft = GeometryPoint(expandedBounds.left, expandedBounds.bottom)
            )
            return RenderRegion(
                id = "rr_${region.regionId}",
                sourceRegionId = region.regionId,
                sourceText = sourceRegion.sourceText,
                translatedText = region.translatedText,
                targetPolygon = expQuad,
                targetBounds = expandedBounds,
                angleDegrees = angle,
                mode = RenderMode.EXPANDED_REPLACEMENT,
                textSizePx = step3Result.fittedTextSizePx,
                lineCount = step3Result.lineCount,
                backgroundStyle = BackgroundStyle.TRANSPARENT,
                foregroundColor = 0xFFFFD700.toInt()
            )
        }

        // Step 4: Callout Card
        return layoutCalloutCard(region, request, estFontHeight)
    }

    private fun layoutCalloutCard(region: TranslatedRegion, request: TranslationLayoutRequest, fontHeight: Float): RenderRegion {
        val origBounds = region.sourceRegion.bounds
        val cardWidth = max(280f, min(request.overlayWidth * 0.8f, origBounds.width * 1.3f))
        val cardHeight = max(120f, origBounds.height * 1.2f)

        var cardLeft = origBounds.right + 20f
        if (cardLeft + cardWidth > request.overlayWidth - 20f) {
            cardLeft = max(20f, origBounds.left - cardWidth - 20f)
        }
        val cardTop = max(40f, min(request.overlayHeight - cardHeight - 40f, origBounds.top))

        val cardBounds = GeometryRect(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight)
        val cardQuad = GeometryQuad(
            topLeft = GeometryPoint(cardBounds.left, cardBounds.top),
            topRight = GeometryPoint(cardBounds.right, cardBounds.top),
            bottomRight = GeometryPoint(cardBounds.right, cardBounds.bottom),
            bottomLeft = GeometryPoint(cardBounds.left, cardBounds.bottom)
        )

        return RenderRegion(
            id = "rr_${region.regionId}",
            sourceRegionId = region.regionId,
            sourceText = region.sourceRegion.sourceText,
            translatedText = region.translatedText,
            targetPolygon = cardQuad,
            targetBounds = cardBounds,
            angleDegrees = 0f,
            mode = RenderMode.CALLOUT_CARD,
            textSizePx = max(24f, fontHeight),
            lineCount = 3,
            backgroundStyle = BackgroundStyle.TRANSLUCENT_CARD,
            foregroundColor = 0xFFFFFFFF.toInt(),
            backgroundColor = 0xE61E1E1E.toInt()
        )
    }

    private fun layoutSubtitle(region: TranslatedRegion, request: TranslationLayoutRequest): RenderRegion {
        val subWidth = request.overlayWidth * 0.9f
        val subHeight = 100f
        val subLeft = (request.overlayWidth - subWidth) / 2f
        val subTop = request.overlayHeight - subHeight - 60f

        val subBounds = GeometryRect(subLeft, subTop, subLeft + subWidth, subTop + subHeight)
        val subQuad = GeometryQuad(
            topLeft = GeometryPoint(subBounds.left, subBounds.top),
            topRight = GeometryPoint(subBounds.right, subBounds.top),
            bottomRight = GeometryPoint(subBounds.right, subBounds.bottom),
            bottomLeft = GeometryPoint(subBounds.left, subBounds.bottom)
        )

        return RenderRegion(
            id = "rr_${region.regionId}",
            sourceRegionId = region.regionId,
            sourceText = region.sourceRegion.sourceText,
            translatedText = region.translatedText,
            targetPolygon = subQuad,
            targetBounds = subBounds,
            angleDegrees = 0f,
            mode = RenderMode.SUBTITLE,
            textSizePx = 26f,
            lineCount = 2,
            backgroundStyle = BackgroundStyle.TRANSLUCENT_CARD,
            foregroundColor = 0xFFFFFFFF.toInt(),
            backgroundColor = 0xCC000000.toInt()
        )
    }
}
