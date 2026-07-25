package com.example.ruzhtranslator.engine.ocr.geometry

import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

enum class CoordinateSpace {
    OCR_IMAGE_PIXELS,
    NORMALIZED_FRAME,
    DISPLAY_PIXELS,
    OVERLAY_PIXELS
}

data class GeometryPoint(
    val x: Float,
    val y: Float
)

data class GeometryQuad(
    val topLeft: GeometryPoint,
    val topRight: GeometryPoint,
    val bottomRight: GeometryPoint,
    val bottomLeft: GeometryPoint
)

data class GeometryRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = max(0f, right - left)
    val height: Float get() = max(0f, bottom - top)
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
    val area: Float get() = width * height

    fun intersectionOverUnion(other: GeometryRect): Float {
        val interLeft = max(left, other.left)
        val interTop = max(top, other.top)
        val interRight = min(right, other.right)
        val interBottom = min(bottom, other.bottom)

        if (interLeft >= interRight || interTop >= interBottom) return 0f

        val interArea = (interRight - interLeft) * (interBottom - interTop)
        val unionArea = area + other.area - interArea
        return if (unionArea > 0f) interArea / unionArea else 0f
    }

    fun intersects(other: GeometryRect): Boolean {
        return left < other.right && right > other.left && top < other.bottom && bottom > other.top
    }

    fun union(other: GeometryRect): GeometryRect {
        return GeometryRect(
            left = min(left, other.left),
            top = min(top, other.top),
            right = max(right, other.right),
            bottom = max(bottom, other.bottom)
        )
    }

    fun expand(horizontal: Float, vertical: Float): GeometryRect {
        return GeometryRect(
            left = left - horizontal,
            top = top - vertical,
            right = right + horizontal,
            bottom = bottom + vertical
        )
    }

    fun clampTo(bounds: GeometryRect): GeometryRect {
        return GeometryRect(
            left = max(bounds.left, min(bounds.right, left)),
            top = max(bounds.top, min(bounds.bottom, top)),
            right = max(bounds.left, min(bounds.right, right)),
            bottom = max(bounds.top, min(bounds.bottom, bottom))
        )
    }
}

fun GeometryQuad.center(): GeometryPoint {
    return GeometryPoint(
        x = (topLeft.x + topRight.x + bottomRight.x + bottomLeft.x) / 4f,
        y = (topLeft.y + topRight.y + bottomRight.y + bottomLeft.y) / 4f
    )
}

fun GeometryQuad.axisAlignedBounds(): GeometryRect {
    val minX = min(min(topLeft.x, topRight.x), min(bottomRight.x, bottomLeft.x))
    val maxX = max(max(topLeft.x, topRight.x), max(bottomRight.x, bottomLeft.x))
    val minY = min(min(topLeft.y, topRight.y), min(bottomRight.y, bottomLeft.y))
    val maxY = max(max(topLeft.y, topRight.y), max(bottomRight.y, bottomLeft.y))
    return GeometryRect(minX, minY, maxX, maxY)
}

fun GeometryQuad.width(): Float {
    val topWidth = Math.hypot((topRight.x - topLeft.x).toDouble(), (topRight.y - topLeft.y).toDouble()).toFloat()
    val bottomWidth = Math.hypot((bottomRight.x - bottomLeft.x).toDouble(), (bottomRight.y - bottomLeft.y).toDouble()).toFloat()
    return (topWidth + bottomWidth) / 2f
}

fun GeometryQuad.height(): Float {
    val leftHeight = Math.hypot((bottomLeft.x - topLeft.x).toDouble(), (bottomLeft.y - topLeft.y).toDouble()).toFloat()
    val rightHeight = Math.hypot((bottomRight.x - topRight.x).toDouble(), (bottomRight.y - topRight.y).toDouble()).toFloat()
    return (leftHeight + rightHeight) / 2f
}

fun GeometryQuad.rotationDegrees(): Float {
    val dx = (topRight.x - topLeft.x).toDouble()
    val dy = (topRight.y - topLeft.y).toDouble()
    return Math.toDegrees(atan2(dy, dx)).toFloat()
}

fun GeometryQuad.area(): Float {
    val x1 = topLeft.x; val y1 = topLeft.y
    val x2 = topRight.x; val y2 = topRight.y
    val x3 = bottomRight.x; val y3 = bottomRight.y
    val x4 = bottomLeft.x; val y4 = bottomLeft.y
    return 0.5f * kotlin.math.abs((x1*y2 + x2*y3 + x3*y4 + x4*y1) - (y1*x2 + y2*x3 + y3*x4 + y4*x1))
}

fun GeometryQuad.isValid(): Boolean {
    return area() > 0.1f && width() > 0.1f && height() > 0.1f
}

fun GeometryQuad.toNormalized(width: Int, height: Int): GeometryQuad {
    if (width <= 0 || height <= 0) return this
    val w = width.toFloat()
    val h = height.toFloat()
    return GeometryQuad(
        topLeft = GeometryPoint(topLeft.x / w, topLeft.y / h),
        topRight = GeometryPoint(topRight.x / w, topRight.y / h),
        bottomRight = GeometryPoint(bottomRight.x / w, bottomRight.y / h),
        bottomLeft = GeometryPoint(bottomLeft.x / w, bottomLeft.y / h)
    )
}

fun GeometryQuad.hasStrongPerspectiveDistortion(): Boolean {
    val topW = Math.hypot((topRight.x - topLeft.x).toDouble(), (topRight.y - topLeft.y).toDouble()).toFloat()
    val botW = Math.hypot((bottomRight.x - bottomLeft.x).toDouble(), (bottomRight.y - bottomLeft.y).toDouble()).toFloat()
    val leftH = Math.hypot((bottomLeft.x - topLeft.x).toDouble(), (bottomLeft.y - topLeft.y).toDouble()).toFloat()
    val rightH = Math.hypot((bottomRight.x - topRight.x).toDouble(), (bottomRight.y - topRight.y).toDouble()).toFloat()

    val widthRatio = if (min(topW, botW) > 0f) max(topW, botW) / min(topW, botW) else 1f
    val heightRatio = if (min(leftH, rightH) > 0f) max(leftH, rightH) / min(leftH, rightH) else 1f

    return widthRatio > 1.4f || heightRatio > 1.4f
}
