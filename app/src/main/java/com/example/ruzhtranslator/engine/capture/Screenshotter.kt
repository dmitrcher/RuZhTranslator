package com.example.ruzhtranslator.engine.capture

import android.graphics.Bitmap

data class CapturedFrame(
    val bitmap: Bitmap,
    val timestamp: Long = System.currentTimeMillis()
)

interface Screenshotter {
    suspend fun capture(): CapturedFrame?
    fun close()
}
