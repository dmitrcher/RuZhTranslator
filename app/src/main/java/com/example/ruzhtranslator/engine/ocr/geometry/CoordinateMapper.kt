package com.example.ruzhtranslator.engine.ocr.geometry

import kotlin.math.max

class CoordinateMapper {

    fun ocrToNormalized(point: GeometryPoint, frame: FrameGeometry): GeometryPoint {
        if (frame.sourceWidth <= 0 || frame.sourceHeight <= 0) return point
        return GeometryPoint(point.x / frame.sourceWidth, point.y / frame.sourceHeight)
    }

    fun ocrToNormalized(quad: GeometryQuad, frame: FrameGeometry): GeometryQuad {
        return quad.toNormalized(frame.sourceWidth, frame.sourceHeight)
    }

    fun normalizedToOverlay(point: GeometryPoint, frame: FrameGeometry): GeometryPoint {
        return GeometryPoint(point.x * frame.overlayWidth, point.y * frame.overlayHeight)
    }

    fun normalizedToOverlay(quad: GeometryQuad, frame: FrameGeometry): GeometryQuad {
        val w = frame.overlayWidth.toFloat()
        val h = frame.overlayHeight.toFloat()
        return GeometryQuad(
            topLeft = GeometryPoint(quad.topLeft.x * w, quad.topLeft.y * h),
            topRight = GeometryPoint(quad.topRight.x * w, quad.topRight.y * h),
            bottomRight = GeometryPoint(quad.bottomRight.x * w, quad.bottomRight.y * h),
            bottomLeft = GeometryPoint(quad.bottomLeft.x * w, quad.bottomLeft.y * h)
        )
    }

    fun normalizedToOverlay(rect: GeometryRect, frame: FrameGeometry): GeometryRect {
        val w = frame.overlayWidth.toFloat()
        val h = frame.overlayHeight.toFloat()
        return GeometryRect(
            left = rect.left * w,
            top = rect.top * h,
            right = rect.right * w,
            bottom = rect.bottom * h
        )
    }

    fun displayToOverlay(point: GeometryPoint, frame: FrameGeometry): GeometryPoint {
        val scaleX = if (frame.displayWidth > 0) frame.overlayWidth.toFloat() / frame.displayWidth else 1f
        val scaleY = if (frame.displayHeight > 0) frame.overlayHeight.toFloat() / frame.displayHeight else 1f
        return GeometryPoint(point.x * scaleX, point.y * scaleY)
    }
}
