package com.example.ruzhtranslator.engine.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

class ImagePreprocessor {
    fun preprocess(bitmap: Bitmap, maxDimension: Int = 1920, grayscale: Boolean = false): Bitmap {
        var result = bitmap
        val width = bitmap.width
        val height = bitmap.height

        if (width > maxDimension || height > maxDimension) {
            val scale = maxDimension.toFloat() / Math.max(width, height)
            val newWidth = (width * scale).toInt()
            val newHeight = (height * scale).toInt()
            result = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
        }

        if (grayscale) {
            val grayBitmap = Bitmap.createBitmap(result.width, result.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(grayBitmap)
            val paint = Paint()
            val colorMatrix = ColorMatrix().apply { setSaturation(0f) }
            paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
            canvas.drawBitmap(result, 0f, 0f, paint)
            return grayBitmap
        }

        return result
    }
}
