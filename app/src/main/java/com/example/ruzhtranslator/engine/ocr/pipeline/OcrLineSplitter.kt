package com.example.ruzhtranslator.engine.ocr.pipeline

import com.example.ruzhtranslator.engine.ocr.geometry.*
import kotlin.math.abs
import kotlin.math.max

data class LineSplitConfig(
    val minimumElementCount: Int = 3,
    val characterWidthMultiplier: Float = 2.5f,
    val medianGapMultiplier: Float = 3.0f,
    val maximumVerticalCenterDeviationRatio: Float = 0.5f
)

class OcrLineSplitter(
    private val config: LineSplitConfig = LineSplitConfig()
) {

    fun split(line: OcrLine): List<OcrLine> {
        if (line.elements.size < config.minimumElementCount) {
            return listOf(line)
        }

        val isHorizontal = line.writingDirection != WritingDirection.VERTICAL
        val sortedElements = if (isHorizontal) {
            line.elements.sortedBy { it.polygon.center().x }
        } else {
            line.elements.sortedBy { it.polygon.center().y }
        }

        // Calculate element gaps
        val gaps = mutableListOf<Float>()
        for (i in 0 until sortedElements.size - 1) {
            val curr = sortedElements[i].polygon.axisAlignedBounds()
            val next = sortedElements[i + 1].polygon.axisAlignedBounds()
            val gap = if (isHorizontal) next.left - curr.right else next.top - curr.bottom
            if (gap > 0f) gaps.add(gap)
        }

        if (gaps.isEmpty()) return listOf(line)

        val medianGap = gaps.sorted()[gaps.size / 2]
        val medianCharWidth = sortedElements.map { it.polygon.width() }.sorted()[sortedElements.size / 2]

        val splitIndices = mutableListOf<Int>()
        for (i in 0 until sortedElements.size - 1) {
            val curr = sortedElements[i].polygon.axisAlignedBounds()
            val next = sortedElements[i + 1].polygon.axisAlignedBounds()
            val gap = if (isHorizontal) next.left - curr.right else next.top - curr.bottom

            val splitThreshold = max(medianCharWidth * config.characterWidthMultiplier, medianGap * config.medianGapMultiplier)
            if (gap > splitThreshold) {
                splitIndices.add(i + 1)
            }
        }

        if (splitIndices.isEmpty()) return listOf(line)

        val resultLines = mutableListOf<OcrLine>()
        var startIndex = 0
        val allIndices = splitIndices + listOf(sortedElements.size)

        for ((partIndex, endIndex) in allIndices.withIndex()) {
            val subElements = sortedElements.subList(startIndex, endIndex)
            if (subElements.isNotEmpty()) {
                val subText = subElements.joinToString(if (isHorizontal) "" else "") { it.text }
                var mergedBounds = subElements.first().polygon.axisAlignedBounds()
                for (elem in subElements.drop(1)) {
                    mergedBounds = mergedBounds.union(elem.polygon.axisAlignedBounds())
                }

                val subQuad = GeometryQuad(
                    topLeft = GeometryPoint(mergedBounds.left, mergedBounds.top),
                    topRight = GeometryPoint(mergedBounds.right, mergedBounds.top),
                    bottomRight = GeometryPoint(mergedBounds.right, mergedBounds.bottom),
                    bottomLeft = GeometryPoint(mergedBounds.left, mergedBounds.bottom)
                )

                val subNormalized = subQuad.toNormalized(line.sourceImageWidth, line.sourceImageHeight)
                val subNormBounds = mergedBounds.toNormalized(line.sourceImageWidth, line.sourceImageHeight)

                resultLines.add(
                    line.copy(
                        id = "${line.id}_part$partIndex",
                        originalLineIndex = line.originalLineIndex,
                        text = subText,
                        polygon = subQuad,
                        normalizedPolygon = subNormalized,
                        axisAlignedBounds = mergedBounds,
                        normalizedBounds = subNormBounds,
                        elements = subElements
                    )
                )
            }
            startIndex = endIndex
        }

        return if (resultLines.isNotEmpty()) resultLines else listOf(line)
    }

    private fun GeometryRect.toNormalized(w: Int, h: Int): GeometryRect {
        if (w <= 0 || h <= 0) return this
        return GeometryRect(left / w, top / h, right / w, bottom / h)
    }
}
