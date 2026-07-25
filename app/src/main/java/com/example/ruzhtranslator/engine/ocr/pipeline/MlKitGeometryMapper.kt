package com.example.ruzhtranslator.engine.ocr.pipeline

import android.graphics.Point
import android.graphics.Rect
import com.example.ruzhtranslator.engine.ocr.geometry.*
import kotlin.math.abs
import kotlin.math.atan2

class MlKitGeometryMapper {

    fun normalizeQuadPoints(points: List<GeometryPoint>): GeometryQuad? {
        if (points.size < 4) return null

        val centerX = points.map { it.x }.average().toFloat()
        val centerY = points.map { it.y }.average().toFloat()

        val topPoints = points.filter { it.y <= centerY }.sortedBy { it.x }
        val bottomPoints = points.filter { it.y > centerY }.sortedBy { it.x }

        val topLeft = if (topPoints.isNotEmpty()) topPoints.first() else points[0]
        val topRight = if (topPoints.size > 1) topPoints.last() else points[1]
        val bottomLeft = if (bottomPoints.isNotEmpty()) bottomPoints.first() else points[3]
        val bottomRight = if (bottomPoints.size > 1) bottomPoints.last() else points[2]

        val quad = GeometryQuad(topLeft, topRight, bottomRight, bottomLeft)
        return if (quad.isValid()) quad else null
    }

    fun rectToQuad(rect: Rect): GeometryQuad {
        return GeometryQuad(
            topLeft = GeometryPoint(rect.left.toFloat(), rect.top.toFloat()),
            topRight = GeometryPoint(rect.right.toFloat(), rect.top.toFloat()),
            bottomRight = GeometryPoint(rect.right.toFloat(), rect.bottom.toFloat()),
            bottomLeft = GeometryPoint(rect.left.toFloat(), rect.bottom.toFloat())
        )
    }

    fun mapPointsToQuad(cornerPoints: Array<Point>?, boundingBox: Rect?): GeometryQuad {
        if (cornerPoints != null && cornerPoints.size >= 4) {
            val points = cornerPoints.map { GeometryPoint(it.x.toFloat(), it.y.toFloat()) }
            val quad = normalizeQuadPoints(points)
            if (quad != null) return quad
        }
        if (boundingBox != null) {
            return rectToQuad(boundingBox)
        }
        return GeometryQuad(
            GeometryPoint(0f, 0f),
            GeometryPoint(0f, 0f),
            GeometryPoint(0f, 0f),
            GeometryPoint(0f, 0f)
        )
    }

    fun calculateAngleDegrees(quad: GeometryQuad, mlKitAngle: Float?): Float {
        val dx = (quad.topRight.x - quad.topLeft.x).toDouble()
        val dy = (quad.topRight.y - quad.topLeft.y).toDouble()
        val calculated = Math.toDegrees(atan2(dy, dx)).toFloat()

        if (mlKitAngle != null && abs(calculated - mlKitAngle) < 15f) {
            return mlKitAngle
        }
        return calculated
    }

    fun generateStableLineId(
        text: String,
        quad: GeometryQuad,
        blockIndex: Int,
        lineIndex: Int
    ): String {
        val normalizedText = text.trim().lowercase()
        val center = quad.center()
        val gridX = (center.x / 10f).toInt() * 10
        val gridY = (center.y / 10f).toInt() * 10
        val gridW = (quad.width() / 10f).toInt() * 10
        val gridH = (quad.height() / 10f).toInt() * 10
        return "b${blockIndex}_l${lineIndex}_${gridX}_${gridY}_${gridW}_${gridH}_${normalizedText.hashCode()}"
    }
}
