package com.example.ruzhtranslator.engine.ocr.pipeline

import com.example.ruzhtranslator.engine.ocr.geometry.*
import kotlin.math.abs

class WritingDirectionDetector {

    fun detect(line: OcrLine): WritingDirection {
        val quad = line.polygon
        val width = quad.width()
        val height = quad.height()

        if (line.elements.size >= 2) {
            val firstCenter = line.elements.first().polygon.center()
            val lastCenter = line.elements.last().polygon.center()
            val dx = abs(lastCenter.x - firstCenter.x)
            val dy = abs(lastCenter.y - firstCenter.y)

            if (dy > dx * 1.5f && height > width) {
                return WritingDirection.VERTICAL
            }
            if (dx > dy * 1.5f && width > height * 0.8f) {
                return WritingDirection.HORIZONTAL
            }
        }

        val absAngle = abs(line.angleDegrees)
        if (absAngle in 75f..105f) {
            return WritingDirection.VERTICAL
        }

        return if (width >= height * 1.2f) {
            WritingDirection.HORIZONTAL
        } else if (height > width * 1.5f) {
            WritingDirection.VERTICAL
        } else {
            WritingDirection.UNKNOWN
        }
    }
}
