package com.example.ruzhtranslator.service.overlay.tracking

import com.example.ruzhtranslator.engine.ocr.geometry.GeometryPoint
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryQuad
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryRect
import com.example.ruzhtranslator.service.overlay.layout.RenderRegion
import kotlin.math.abs
import kotlin.math.max

enum class TrackState {
    NEW,
    STABLE,
    MOVED,
    TEXT_CHANGED,
    MISSING,
    EXPIRED
}

data class RegionMatchScore(
    val textScore: Float,
    val iouScore: Float,
    val centerScore: Float,
    val sizeScore: Float,
    val angleScore: Float,
    val totalScore: Float
)

data class TrackedRegionItem(
    val id: String,
    val renderRegion: RenderRegion,
    val trackState: TrackState,
    val missingFrames: Int = 0,
    val lastSeenTimestampMs: Long = System.currentTimeMillis()
)

class TextRegionTracker(
    private val smoothingFactor: Float = 0.3f,
    private val maxMissingFrames: Int = 3
) {
    private val activeTrackedItems = mutableListOf<TrackedRegionItem>()

    fun updateTracks(newRegions: List<RenderRegion>): List<RenderRegion> {
        val now = System.currentTimeMillis()
        val updatedList = mutableListOf<TrackedRegionItem>()
        val unmatchedNew = newRegions.toMutableList()

        for (tracked in activeTrackedItems) {
            var bestMatch: RenderRegion? = null
            var bestScore = 0f

            val iterator = unmatchedNew.iterator()
            while (iterator.hasNext()) {
                val candidate = iterator.next()
                val score = calculateMatchScore(tracked.renderRegion, candidate)
                if (score.totalScore > 0.45f && score.totalScore > bestScore) {
                    bestScore = score.totalScore
                    bestMatch = candidate
                }
            }

            if (bestMatch != null) {
                unmatchedNew.remove(bestMatch)

                val oldRect = tracked.renderRegion.targetBounds
                val newRect = bestMatch.targetBounds

                val dist = abs(oldRect.centerX - newRect.centerX) + abs(oldRect.centerY - newRect.centerY)
                val isMoved = dist > 8f
                val isTextChanged = tracked.renderRegion.translatedText != bestMatch.translatedText

                val state = when {
                    isTextChanged -> TrackState.TEXT_CHANGED
                    isMoved -> TrackState.MOVED
                    else -> TrackState.STABLE
                }

                val smoothedRect = if (state == TrackState.STABLE || state == TrackState.MOVED) {
                    GeometryRect(
                        left = oldRect.left * (1f - smoothingFactor) + newRect.left * smoothingFactor,
                        top = oldRect.top * (1f - smoothingFactor) + newRect.top * smoothingFactor,
                        right = oldRect.right * (1f - smoothingFactor) + newRect.right * smoothingFactor,
                        bottom = oldRect.bottom * (1f - smoothingFactor) + newRect.bottom * smoothingFactor
                    )
                } else {
                    newRect
                }

                val smoothedQuad = GeometryQuad(
                    topLeft = GeometryPoint(smoothedRect.left, smoothedRect.top),
                    topRight = GeometryPoint(smoothedRect.right, smoothedRect.top),
                    bottomRight = GeometryPoint(smoothedRect.right, smoothedRect.bottom),
                    bottomLeft = GeometryPoint(smoothedRect.left, smoothedRect.bottom)
                )

                val updatedRenderRegion = bestMatch.copy(
                    targetBounds = smoothedRect,
                    targetPolygon = smoothedQuad
                )

                updatedList.add(
                    TrackedRegionItem(
                        id = tracked.id,
                        renderRegion = updatedRenderRegion,
                        trackState = state,
                        missingFrames = 0,
                        lastSeenTimestampMs = now
                    )
                )
            } else {
                // Handle missing frame grace period
                if (tracked.missingFrames + 1 < maxMissingFrames) {
                    updatedList.add(
                        tracked.copy(
                            trackState = TrackState.MISSING,
                            missingFrames = tracked.missingFrames + 1
                        )
                    )
                }
            }
        }

        // Add brand new regions
        for (brandNew in unmatchedNew) {
            updatedList.add(
                TrackedRegionItem(
                    id = brandNew.id,
                    renderRegion = brandNew,
                    trackState = TrackState.NEW,
                    missingFrames = 0,
                    lastSeenTimestampMs = now
                )
            )
        }

        activeTrackedItems.clear()
        activeTrackedItems.addAll(updatedList)

        return activeTrackedItems.map { it.renderRegion }
    }

    private fun calculateMatchScore(oldItem: RenderRegion, newItem: RenderRegion): RegionMatchScore {
        val textScore = if (oldItem.sourceText == newItem.sourceText) 1.0f else 0.0f
        val iouScore = oldItem.targetBounds.intersectionOverUnion(newItem.targetBounds)

        val maxDim = max(oldItem.targetBounds.width, oldItem.targetBounds.height)
        val centerDist = abs(oldItem.targetBounds.centerX - newItem.targetBounds.centerX) +
                abs(oldItem.targetBounds.centerY - newItem.targetBounds.centerY)
        val centerScore = if (maxDim > 0f) max(0f, 1.0f - (centerDist / (maxDim * 2f))) else 0f

        val total = textScore * 0.4f + iouScore * 0.4f + centerScore * 0.2f
        return RegionMatchScore(textScore, iouScore, centerScore, 0f, 0f, total)
    }

    fun clear() {
        activeTrackedItems.clear()
    }
}
