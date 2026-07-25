package com.example.ruzhtranslator.service.overlay.layout

import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.max

data class TextFitResult(
    val fittedTextSizePx: Float,
    val lineCount: Int,
    val totalHeightPx: Float,
    val overflowed: Boolean
)

class TextSizeFitter {

    fun findLargestFittingSize(
        text: String,
        widthPx: Float,
        heightPx: Float,
        minimumSizePx: Float = 20f,
        maximumSizePx: Float = 60f,
        maximumLines: Int = 10,
        typeface: Typeface = Typeface.DEFAULT
    ): TextFitResult {
        val safeWidth = max(40, widthPx.toInt())
        val safeHeight = max(20, heightPx.toInt())

        val textPaint = TextPaint().apply {
            isAntiAlias = true
            this.typeface = typeface
        }

        var low = minimumSizePx
        var high = maximumSizePx
        var bestSize = minimumSizePx
        var bestLines = 1
        var bestHeight = minimumSizePx
        var fits = false

        while (high - low > 0.5f) {
            val mid = (low + high) / 2f
            textPaint.textSize = mid

            val layout = createStaticLayout(text, textPaint, safeWidth)
            val measuredHeight = layout.height.toFloat()
            val lines = layout.lineCount

            if (measuredHeight <= safeHeight && lines <= maximumLines) {
                bestSize = mid
                bestLines = lines
                bestHeight = measuredHeight
                fits = true
                low = mid
            } else {
                high = mid
            }
        }

        return TextFitResult(
            fittedTextSizePx = bestSize,
            lineCount = bestLines,
            totalHeightPx = bestHeight,
            overflowed = !fits
        )
    }

    @Suppress("DEPRECATION")
    private fun createStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.0f)
                .setIncludePad(false)
                .build()
        } else {
            StaticLayout(text, paint, width, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0f, false)
        }
    }
}
