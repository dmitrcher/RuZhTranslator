package com.example.ruzhtranslator.engine.ocr.pipeline

import com.example.ruzhtranslator.engine.ocr.geometry.*
import kotlin.math.abs

class ReadingOrderResolver {

    fun resolve(lines: List<OcrLine>): List<OcrLine> {
        if (lines.size <= 1) return lines

        val horizontalLines = lines.filter { it.writingDirection != WritingDirection.VERTICAL }
        val verticalLines = lines.filter { it.writingDirection == WritingDirection.VERTICAL }

        val sortedHorizontal = sortHorizontalLines(horizontalLines)
        val sortedVertical = sortVerticalLines(verticalLines)

        return sortedHorizontal + sortedVertical
    }

    private fun sortHorizontalLines(lines: List<OcrLine>): List<OcrLine> {
        if (lines.isEmpty()) return emptyList()

        // Cluster lines by vertical Y center bands
        val sortedByY = lines.sortedBy { it.axisAlignedBounds.centerY }
        val lineBands = mutableListOf<MutableList<OcrLine>>()

        for (line in sortedByY) {
            val band = lineBands.find { b ->
                val avgY = b.map { it.axisAlignedBounds.centerY }.average().toFloat()
                val avgHeight = b.map { it.axisAlignedBounds.height }.average().toFloat()
                abs(line.axisAlignedBounds.centerY - avgY) < avgHeight * 0.5f
            }

            if (band != null) {
                band.add(line)
            } else {
                lineBands.add(mutableListOf(line))
            }
        }

        val result = mutableListOf<OcrLine>()
        for (band in lineBands) {
            band.sortBy { it.axisAlignedBounds.left }
            result.addAll(band)
        }
        return result
    }

    private fun sortVerticalLines(lines: List<OcrLine>): List<OcrLine> {
        // Vertical Chinese columns read right to left, top to bottom
        return lines.sortedWith(
            compareByDescending<OcrLine> { it.axisAlignedBounds.centerX }
                .thenBy { it.axisAlignedBounds.top }
        )
    }
}
