package com.example.ruzhtranslator.service.overlay.layout

class OverlayDensityEvaluator {

    fun isOvercrowded(regions: List<RenderRegion>, overlayWidth: Int, overlayHeight: Int): Boolean {
        if (regions.size > 15) return true
        if (overlayWidth <= 0 || overlayHeight <= 0) return false

        val totalArea = overlayWidth.toFloat() * overlayHeight.toFloat()
        val occupiedArea = regions.sumOf { it.targetBounds.area.toDouble() }.toFloat()

        return (occupiedArea / totalArea) > 0.45f
    }
}
