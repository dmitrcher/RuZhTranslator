package com.example.ruzhtranslator.engine.ocr.pipeline

import com.example.ruzhtranslator.engine.ocr.geometry.*

class OcrPostProcessor(
    private val lineSplitter: OcrLineSplitter = OcrLineSplitter(),
    private val readingOrderResolver: ReadingOrderResolver = ReadingOrderResolver(),
    private val directionDetector: WritingDirectionDetector = WritingDirectionDetector()
) {

    fun process(lines: List<OcrLine>): List<OcrLine> {
        val validLines = lines.filter { line ->
            line.text.isNotBlank() && line.polygon.isValid()
        }

        // Detect writing directions and split merged lines
        val splitLines = mutableListOf<OcrLine>()
        for (line in validLines) {
            val direction = directionDetector.detect(line)
            val updatedLine = line.copy(writingDirection = direction)
            splitLines.addAll(lineSplitter.split(updatedLine))
        }

        // Deduplicate exact or IoU overlapping duplicate lines
        val deduplicated = deduplicate(splitLines)

        // Sort in natural reading order
        return readingOrderResolver.resolve(deduplicated)
    }

    private fun deduplicate(lines: List<OcrLine>): List<OcrLine> {
        val result = mutableListOf<OcrLine>()
        for (line in lines) {
            val duplicateIndex = result.indexOfFirst { existing ->
                val textMatch = existing.text.trim() == line.text.trim()
                val iou = existing.axisAlignedBounds.intersectionOverUnion(line.axisAlignedBounds)
                (textMatch && iou > 0.4f) || iou > 0.85f
            }

            if (duplicateIndex != -1) {
                val existing = result[duplicateIndex]
                val existingConf = existing.confidence ?: 0f
                val lineConf = line.confidence ?: 0f
                if (lineConf > existingConf || line.elements.size > existing.elements.size) {
                    result[duplicateIndex] = line
                }
            } else {
                result.add(line)
            }
        }
        return result
    }
}
