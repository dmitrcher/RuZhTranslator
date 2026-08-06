package com.example.ruzhtranslator.service.overlay.layout

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryRect
import kotlin.math.max
import kotlin.math.min

class BackgroundColorSampler {

    fun sampleColor(bitmap: Bitmap?, bounds: GeometryRect): Int {
        if (bitmap == null || bitmap.isRecycled) return Color.TRANSPARENT

        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return Color.TRANSPARENT

        val left = max(0, min(w - 1, bounds.left.toInt()))
        val top = max(0, min(h - 1, bounds.top.toInt()))
        val right = max(0, min(w, bounds.right.toInt()))
        val bottom = max(0, min(h, bounds.bottom.toInt()))

        if (left >= right || top >= bottom) return Color.TRANSPARENT

        var redSum = 0L
        var greenSum = 0L
        var blueSum = 0L
        var count = 0

        // Sample border pixels around the text bounding box
        val stepX = max(1, (right - left) / 10)
        val stepY = max(1, (bottom - top) / 10)

        for (x in left until right step stepX) {
            val pTop = bitmap.getPixel(x, top)
            val pBottom = bitmap.getPixel(x, min(h - 1, bottom - 1))
            redSum += Color.red(pTop) + Color.red(pBottom)
            greenSum += Color.green(pTop) + Color.green(pBottom)
            blueSum += Color.blue(pTop) + Color.blue(pBottom)
            count += 2
        }

        for (y in top until bottom step stepY) {
            val pLeft = bitmap.getPixel(left, y)
            val pRight = bitmap.getPixel(min(w - 1, right - 1), y)
            redSum += Color.red(pLeft) + Color.red(pRight)
            greenSum += Color.green(pLeft) + Color.green(pRight)
            blueSum += Color.blue(pLeft) + Color.blue(pRight)
            count += 2
        }

        if (count == 0) return Color.TRANSPARENT

        val avgR = (redSum / count).toInt()
        val avgG = (greenSum / count).toInt()
        val avgB = (blueSum / count).toInt()

        return Color.rgb(avgR, avgG, avgB)
    }
}

class TextContrastResolver {

    // Gold/Yellow constant — avoids Color.parseColor() which requires Android runtime
    private val colorGold: Int = 0xFFFFD700.toInt()
    // Black constant — avoids Color.BLACK which requires Android runtime
    private val colorBlack: Int = 0xFF000000.toInt()
    // Transparent constant — avoids Color.TRANSPARENT which requires Android runtime
    private val colorTransparent: Int = 0x00000000

    fun calculateContrastingTextColor(backgroundColor: Int): Int {
        if (backgroundColor == colorTransparent) return colorGold // Yellow default for transparent

        // Bit-mask extraction: no Android framework dependency
        val r = ((backgroundColor shr 16) and 0xFF) / 255f
        val g = ((backgroundColor shr 8) and 0xFF) / 255f
        val b = (backgroundColor and 0xFF) / 255f

        // W3C perceived luminance formula
        val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b

        return if (luminance > 0.5f) {
            colorBlack
        } else {
            colorGold // Bright Gold/Yellow
        }
    }
}

class BackgroundMaskGenerator(
    private val sampler: BackgroundColorSampler = BackgroundColorSampler(),
    private val contrastResolver: TextContrastResolver = TextContrastResolver()
) {

    fun generateMaskStyle(bitmap: Bitmap?, bounds: GeometryRect): Pair<Int, Int> {
        val bgColor = sampler.sampleColor(bitmap, bounds)
        val fgColor = contrastResolver.calculateContrastingTextColor(bgColor)
        return Pair(bgColor, fgColor)
    }
}
