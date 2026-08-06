package com.example.ruzhtranslator.feature.screen

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.BoundingBox
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock
import com.example.ruzhtranslator.engine.capture.Screenshotter
import com.example.ruzhtranslator.engine.ocr.OcrRouter
import com.example.ruzhtranslator.engine.ocr.geometry.FrameGeometry
import com.example.ruzhtranslator.engine.ocr.pipeline.OcrPostProcessor
import com.example.ruzhtranslator.engine.ocr.pipeline.SemanticRegionBuilder
import com.example.ruzhtranslator.engine.translation.TranslationBatcher
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.service.overlay.OverlayController
import com.example.ruzhtranslator.service.overlay.layout.BackgroundMaskGenerator
import com.example.ruzhtranslator.service.overlay.layout.RenderRegion
import com.example.ruzhtranslator.service.overlay.layout.TranslationLayoutEngine
import com.example.ruzhtranslator.service.overlay.layout.TranslationLayoutRequest
import com.example.ruzhtranslator.service.overlay.tracking.TextRegionTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

data class ScreenTranslationState(
    val isCapturing: Boolean = false,
    val isProcessing: Boolean = false,
    val lastCapturedBitmap: Bitmap? = null,
    val ocrBlocks: List<OcrBlock> = emptyList(),
    val renderRegions: List<RenderRegion> = emptyList(),
    val errorMessage: String? = null
)

class ScreenTranslationCoordinator(
    private val ocrRouter: OcrRouter,
    private val translationRouter: TranslationRouter
) {
    private val _state = MutableStateFlow(ScreenTranslationState())
    val state: StateFlow<ScreenTranslationState> = _state.asStateFlow()

    private var screenshotter: Screenshotter? = null
    private var overlayController: OverlayController? = null
    private val requestIdCounter = AtomicLong(0)

    // Pipeline components
    private val ocrPostProcessor = OcrPostProcessor()
    private val semanticRegionBuilder = SemanticRegionBuilder()
    private val translationBatcher = TranslationBatcher(translationRouter)
    private val layoutEngine = TranslationLayoutEngine()
    private val maskGenerator = BackgroundMaskGenerator()
    private val textRegionTracker = TextRegionTracker()

    fun setScreenshotter(screenshotter: Screenshotter) {
        this.screenshotter = screenshotter
    }

    fun setOverlayController(overlayController: OverlayController) {
        this.overlayController = overlayController
    }

    fun onCaptureStarted() {
        _state.value = _state.value.copy(isCapturing = true, errorMessage = null)
    }

    suspend fun translateScreen(sourceLang: Language = Language.CHINESE_SIMPLIFIED, targetLang: Language = Language.RUSSIAN) {
        val shotter = screenshotter ?: run {
            _state.value = _state.value.copy(errorMessage = "MediaProjection не активирован. Нажмите 'Запустить оверлей'.")
            return
        }

        val requestId = requestIdCounter.incrementAndGet()
        _state.value = _state.value.copy(isProcessing = true, errorMessage = null)

        try {
            val frame = shotter.capture()
            if (frame == null) {
                if (requestId == requestIdCounter.get()) {
                    _state.value = _state.value.copy(isProcessing = false, errorMessage = "Не удалось захватить кадр экрана. Попробуйте еще раз.")
                }
                return
            }

            val bitmap = frame.bitmap
            val overlayW = overlayController?.getOverlayWidth() ?: bitmap.width
            val overlayH = overlayController?.getOverlayHeight() ?: bitmap.height

            val frameGeometry = FrameGeometry(
                frameId = frame.timestamp,
                timestampMs = frame.timestamp,
                sourceWidth = bitmap.width,
                sourceHeight = bitmap.height,
                displayWidth = overlayW,
                displayHeight = overlayH,
                overlayWidth = overlayW,
                overlayHeight = overlayH
            )

            // 1. Raw OCR line extraction
            val rawLines = ocrRouter.recognizeLines(bitmap, sourceLang)
            if (requestId != requestIdCounter.get()) return // Discard stale request

            // 2. OCR Post-processing (Line splitting, direction detection, deduplication, reading order)
            val processedLines = ocrPostProcessor.process(rawLines)

            // 3. Semantic region grouping (Combining lines into logical paragraphs/UI blocks)
            val semanticRegions = semanticRegionBuilder.buildRegions(processedLines, sourceLang)

            // 4. Batch translation with region ID tracking and caching
            val translatedRegions = translationBatcher.translateBatch(semanticRegions, sourceLang, targetLang)
            if (requestId != requestIdCounter.get()) return // Discard stale request

            // 5. Layout engine (Exact, Adaptive, Expanded, Callout Card, Subtitle cascade)
            val unTrackedRenderRegions = translatedRegions.map { translatedRegion ->
                val request = TranslationLayoutRequest(
                    region = translatedRegion,
                    overlayWidth = overlayW,
                    overlayHeight = overlayH
                )
                val layoutResult = layoutEngine.layout(request)

                // Background mask & contrast styling
                val (bgColor, fgColor) = maskGenerator.generateMaskStyle(bitmap, layoutResult.targetBounds)
                layoutResult.copy(
                    backgroundColor = bgColor,
                    foregroundColor = fgColor
                )
            }

            // 6. Region tracking & smoothing across frames to eliminate screen flicker
            val trackedRenderRegions = textRegionTracker.updateTracks(unTrackedRenderRegions)

            // 7. Backward-compatible OcrBlock conversion for legacy UI components
            val legacyBlocks = semanticRegions.map { region ->
                val bounds = region.bounds
                OcrBlock(
                    id = region.id,
                    text = region.sourceText,
                    boundingBox = BoundingBox(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt()),
                    confidence = region.groupingConfidence,
                    detectedLanguage = sourceLang,
                    translatedText = translatedRegions.find { it.regionId == region.id }?.translatedText
                )
            }

            if (requestId != requestIdCounter.get()) return // Final check before UI update

            _state.value = ScreenTranslationState(
                isCapturing = true,
                isProcessing = false,
                lastCapturedBitmap = bitmap,
                ocrBlocks = legacyBlocks,
                renderRegions = trackedRenderRegions,
                errorMessage = null
            )

            overlayController?.renderTranslationRegions(trackedRenderRegions)

        } catch (e: Exception) {
            if (e is CancellationException) return
            if (requestId == requestIdCounter.get()) {
                _state.value = _state.value.copy(isProcessing = false, errorMessage = e.message)
            }
        }
    }

    fun clearOverlay() {
        requestIdCounter.incrementAndGet()
        textRegionTracker.clear()
        translationBatcher.clearCache()
        overlayController?.clearOverlay()
        _state.value = _state.value.copy(ocrBlocks = emptyList(), renderRegions = emptyList())
    }

    fun stop() {
        clearOverlay()
        screenshotter?.close()
        screenshotter = null
        _state.value = ScreenTranslationState()
    }
}
