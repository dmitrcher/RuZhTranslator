package com.example.ruzhtranslator.service.overlay.layout

import com.example.ruzhtranslator.engine.ocr.geometry.OcrLine
import com.example.ruzhtranslator.engine.ocr.geometry.height
import kotlin.math.max

class SourceTextMetricsEstimator {

    fun estimateFontHeightPx(lines: List<OcrLine>): Float {
        if (lines.isEmpty()) return 32f

        val symbolHeights = lines.flatMap { line ->
            line.elements.flatMap { elem ->
                elem.symbols.map { it.polygon.height() }
            }
        }.filter { it > 4f }

        if (symbolHeights.isNotEmpty()) {
            val sorted = symbolHeights.sorted()
            return sorted[sorted.size / 2]
        }

        val elementHeights = lines.flatMap { line ->
            line.elements.map { it.polygon.height() }
        }.filter { it > 4f }

        if (elementHeights.isNotEmpty()) {
            val sorted = elementHeights.sorted()
            return sorted[sorted.size / 2]
        }

        val lineHeights = lines.map { it.axisAlignedBounds.height }.filter { it > 4f }
        if (lineHeights.isNotEmpty()) {
            val sorted = lineHeights.sorted()
            return max(18f, sorted[sorted.size / 2] * 0.8f)
        }

        return 32f
    }
}
