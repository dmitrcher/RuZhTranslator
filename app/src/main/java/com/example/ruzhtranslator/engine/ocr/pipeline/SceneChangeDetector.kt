package com.example.ruzhtranslator.engine.ocr.pipeline

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Lightweight scene change detector.
 * Downsamples frames to a low resolution (e.g., 32x32) and calculates grayscale difference
 * to detect whether screen content has changed significantly enough to warrant a full OCR re-run.
 */
class SceneChangeDetector(
    private val sampleWidth: Int = 32,
    private val sampleHeight: Int = 32,
    private val diffThresholdRatio: Float = 0.03f // 3% pixel difference threshold
) {
    private var lastGrayscaleBuffer: IntArray? = null

    fun hasSceneChanged(bitmap: Bitmap): Boolean {
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleWidth, sampleHeight, false)
        val currentBuffer = IntArray(sampleWidth * sampleHeight)
        scaled.getPixels(currentBuffer, 0, sampleWidth, 0, 0, sampleWidth, sampleHeight)
        if (scaled != bitmap) {
            scaled.recycle()
        }

        val previousBuffer = lastGrayscaleBuffer
        if (previousBuffer == null || previousBuffer.size != currentBuffer.size) {
            lastGrayscaleBuffer = currentBuffer
            return true
        }

        var changedPixels = 0
        val totalPixels = currentBuffer.size

        for (i in 0 until totalPixels) {
            val p1 = currentBuffer[i]
            val p2 = previousBuffer[i]

            // Fast Luminance: Y = 0.299R + 0.587G + 0.114B
            val gray1 = (Color.red(p1) * 299 + Color.green(p1) * 587 + Color.blue(p1) * 114) / 1000
            val gray2 = (Color.red(p2) * 299 + Color.green(p2) * 587 + Color.blue(p2) * 114) / 1000

            if (abs(gray1 - gray2) > 25) {
                changedPixels++
            }
        }

        val diffRatio = changedPixels.toFloat() / totalPixels.toFloat()
        val changed = diffRatio >= diffThresholdRatio

        if (changed) {
            lastGrayscaleBuffer = currentBuffer
        }

        return changed
    }

    fun reset() {
        lastGrayscaleBuffer = null
    }
}
