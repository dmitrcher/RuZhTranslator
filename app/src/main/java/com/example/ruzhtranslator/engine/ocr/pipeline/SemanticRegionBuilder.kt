package com.example.ruzhtranslator.engine.ocr.pipeline

import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.engine.ocr.geometry.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class SemanticRegionType {
    SINGLE_LINE_UI,
    MULTI_LINE_PARAGRAPH,
    DIALOG_BUBBLE,
    SUBTITLE,
    VERTICAL_COLUMN,
    UNKNOWN
}

data class SemanticTextRegion(
    val id: String,
    val sourceLines: List<OcrLine>,
    val sourceText: String,
    val polygon: GeometryQuad,
    val normalizedPolygon: GeometryQuad,
    val bounds: GeometryRect,
    val normalizedBounds: GeometryRect,
    val angleDegrees: Float,
    val writingDirection: WritingDirection,
    val regionType: SemanticRegionType,
    val groupingConfidence: Float
)

data class SemanticGroupingConfig(
    val maximumAngleDifferenceDegrees: Float = 15f,
    val maximumLineGapHeightRatio: Float = 1.8f,
    val minimumHorizontalOverlapRatio: Float = 0.3f,
    val maximumTextHeightRatio: Float = 1.6f,
    val sameBlockBonus: Float = 0.3f,
    val alignmentBonus: Float = 0.2f,
    val minimumMergeScore: Float = 0.65f
)

interface RegionTextComposer {
    fun compose(lines: List<OcrLine>, language: Language): String
}

class DefaultRegionTextComposer : RegionTextComposer {
    override fun compose(lines: List<OcrLine>, language: Language): String {
        if (lines.isEmpty()) return ""
        if (lines.size == 1) return lines.first().text.trim()

        return if (language == Language.CHINESE_SIMPLIFIED || language == Language.CHINESE_TRADITIONAL) {
            lines.joinToString("") { it.text.trim() }
        } else {
            lines.joinToString(" ") { it.text.trim() }
        }
    }
}

class SemanticRegionBuilder(
    private val config: SemanticGroupingConfig = SemanticGroupingConfig(),
    private val textComposer: RegionTextComposer = DefaultRegionTextComposer()
) {

    fun buildRegions(lines: List<OcrLine>, language: Language = Language.CHINESE_SIMPLIFIED): List<SemanticTextRegion> {
        if (lines.isEmpty()) return emptyList()

        val unusedLines = lines.toMutableList()
        val regions = mutableListOf<SemanticTextRegion>()
        var regionCounter = 0

        while (unusedLines.isNotEmpty()) {
            val seed = unusedLines.removeAt(0)
            val currentGroup = mutableListOf(seed)

            var addedNew = true
            while (addedNew) {
                addedNew = false
                val iterator = unusedLines.iterator()
                while (iterator.hasNext()) {
                    val candidate = iterator.next()
                    if (shouldMerge(currentGroup, candidate)) {
                        currentGroup.add(candidate)
                        iterator.remove()
                        addedNew = true
                    }
                }
            }

            // Create merged SemanticTextRegion
            regionCounter++
            regions.add(createRegion("reg_$regionCounter", currentGroup, language))
        }

        return regions
    }

    private fun shouldMerge(group: List<OcrLine>, candidate: OcrLine): Boolean {
        // Compare candidate with the last line in group
        val last = group.last()

        if (last.writingDirection != candidate.writingDirection) return false
        if (abs(last.angleDegrees - candidate.angleDegrees) > config.maximumAngleDifferenceDegrees) return false

        val h1 = last.axisAlignedBounds.height
        val h2 = candidate.axisAlignedBounds.height
        val heightRatio = max(h1, h2) / min(h1, h2)
        if (heightRatio > config.maximumTextHeightRatio) return false

        var score = 0f

        // Same original ML Kit block bonus
        if (last.originalBlockIndex == candidate.originalBlockIndex) {
            score += config.sameBlockBonus
        }

        if (last.writingDirection == WritingDirection.VERTICAL) {
            // Vertical Chinese text: check horizontal gap between columns
            val xGap = abs(candidate.axisAlignedBounds.centerX - last.axisAlignedBounds.centerX)
            val avgWidth = (last.axisAlignedBounds.width + candidate.axisAlignedBounds.width) / 2f
            if (xGap < avgWidth * config.maximumLineGapHeightRatio) {
                score += 0.5f
            }
        } else {
            // Horizontal text: check vertical gap between lines
            val yGap = candidate.axisAlignedBounds.top - last.axisAlignedBounds.bottom
            val avgHeight = (h1 + h2) / 2f
            if (yGap in (-avgHeight * 0.5f)..(avgHeight * config.maximumLineGapHeightRatio)) {
                score += 0.5f
            }

            // Check horizontal overlap
            val overlapLeft = max(last.axisAlignedBounds.left, candidate.axisAlignedBounds.left)
            val overlapRight = min(last.axisAlignedBounds.right, candidate.axisAlignedBounds.right)
            val overlapWidth = max(0f, overlapRight - overlapLeft)
            val minWidth = min(last.axisAlignedBounds.width, candidate.axisAlignedBounds.width)

            if (minWidth > 0f && (overlapWidth / minWidth) >= config.minimumHorizontalOverlapRatio) {
                score += 0.3f
            }

            // Check alignment (left or right aligned)
            val leftDiff = abs(last.axisAlignedBounds.left - candidate.axisAlignedBounds.left)
            if (leftDiff < avgHeight * 1.5f) {
                score += config.alignmentBonus
            }
        }

        return score >= config.minimumMergeScore
    }

    private fun createRegion(id: String, lines: List<OcrLine>, language: Language): SemanticTextRegion {
        val sortedLines = lines.sortedWith(
            compareBy<OcrLine> { it.axisAlignedBounds.top }.thenBy { it.axisAlignedBounds.left }
        )

        var mergedBounds = sortedLines.first().axisAlignedBounds
        for (line in sortedLines.drop(1)) {
            mergedBounds = mergedBounds.union(line.axisAlignedBounds)
        }

        val firstQuad = sortedLines.first().polygon
        val lastQuad = sortedLines.last().polygon

        val mergedQuad = GeometryQuad(
            topLeft = firstQuad.topLeft,
            topRight = firstQuad.topRight,
            bottomRight = lastQuad.bottomRight,
            bottomLeft = lastQuad.bottomLeft
        )

        val srcW = sortedLines.first().sourceImageWidth
        val srcH = sortedLines.first().sourceImageHeight

        val normQuad = mergedQuad.toNormalized(srcW, srcH)
        val normBounds = GeometryRect(
            mergedBounds.left / srcW,
            mergedBounds.top / srcH,
            mergedBounds.right / srcW,
            mergedBounds.bottom / srcH
        )

        val composedText = textComposer.compose(sortedLines, language)
        val type = when {
            lines.size == 1 && lines.first().writingDirection == WritingDirection.VERTICAL -> SemanticRegionType.VERTICAL_COLUMN
            lines.size == 1 -> SemanticRegionType.SINGLE_LINE_UI
            lines.size >= 2 -> SemanticRegionType.MULTI_LINE_PARAGRAPH
            else -> SemanticRegionType.UNKNOWN
        }

        val avgConfidence = sortedLines.mapNotNull { it.confidence }.average().toFloat()

        return SemanticTextRegion(
            id = id,
            sourceLines = sortedLines,
            sourceText = composedText,
            polygon = mergedQuad,
            normalizedPolygon = normQuad,
            bounds = mergedBounds,
            normalizedBounds = normBounds,
            angleDegrees = sortedLines.first().angleDegrees,
            writingDirection = sortedLines.first().writingDirection,
            regionType = type,
            groupingConfidence = if (avgConfidence.isNaN()) 0.9f else avgConfidence
        )
    }
}
