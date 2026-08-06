package com.example.ruzhtranslator.engine.capture

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MediaProjectionScreenshotter(
    private val context: Context,
    private val mediaProjection: MediaProjection,
    private val width: Int,
    private val height: Int,
    private val densityDpi: Int
) : Screenshotter {

    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        @SuppressLint("WrongConstant")
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        virtualDisplay = mediaProjection.createVirtualDisplay(
            "RuZhScreenCapture",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            mainHandler
        )
    }

    override suspend fun capture(): CapturedFrame? = withContext(Dispatchers.IO) {
        val reader = imageReader ?: return@withContext null
        for (attempt in 1..15) {
            var image: Image? = null
            try {
                image = reader.acquireLatestImage() ?: reader.acquireNextImage()
                if (image != null) {
                    val planes = image.planes
                    val buffer = planes[0].buffer
                    val pixelStride = planes[0].pixelStride
                    val rowStride = planes[0].rowStride
                    val rowPadding = rowStride - pixelStride * width

                    val rawWidth = width + rowPadding / pixelStride
                    val fullBitmap = Bitmap.createBitmap(
                        rawWidth,
                        height,
                        Bitmap.Config.ARGB_8888
                    )
                    fullBitmap.copyPixelsFromBuffer(buffer)
                    val realWidth = Math.min(width, fullBitmap.width)
                    val realHeight = Math.min(height, fullBitmap.height)
                    val croppedBitmap = if (realWidth == rawWidth && realHeight == height) {
                        fullBitmap
                    } else {
                        val cropped = Bitmap.createBitmap(fullBitmap, 0, 0, realWidth, realHeight)
                        fullBitmap.recycle() // Recycle intermediate full-sized bitmap to free native memory immediately
                        cropped
                    }
                    return@withContext CapturedFrame(croppedBitmap)
                }
            } catch (_: Exception) {
            } finally {
                image?.close()
            }
            delay(100)
        }
        return@withContext null
    }

    override fun close() {
        try {
            virtualDisplay?.release()
            imageReader?.close()
            mediaProjection.stop()
        } catch (_: Exception) {
        } finally {
            virtualDisplay = null
            imageReader = null
        }
    }
}
