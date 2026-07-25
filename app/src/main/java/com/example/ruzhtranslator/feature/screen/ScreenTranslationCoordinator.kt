package com.example.ruzhtranslator.feature.screen

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.engine.capture.Screenshotter
import com.example.ruzhtranslator.engine.ocr.OcrRouter
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.service.overlay.OverlayController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenTranslationState(
    val isCapturing: Boolean = false,
    val isProcessing: Boolean = false,
    val lastCapturedBitmap: Bitmap? = null,
    val ocrBlocks: List<OcrBlock> = emptyList(),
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

        _state.value = _state.value.copy(isProcessing = true, errorMessage = null)
        try {
            val frame = shotter.capture()
            if (frame == null) {
                _state.value = _state.value.copy(isProcessing = false, errorMessage = "Не удалось захватить кадр экрана. Попробуйте еще раз.")
                return
            }

            val blocks = ocrRouter.recognize(frame.bitmap, sourceLang)
            val translatedBlocks = mutableListOf<OcrBlock>()

            for (block in blocks) {
                if (block.text.isBlank()) continue
                val req = TranslationRequest(block.text, sourceLang, targetLang)
                val res = try {
                    translationRouter.translate(req).translatedText
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    block.text
                }
                translatedBlocks.add(block.copy(translatedText = res))
            }

            _state.value = ScreenTranslationState(
                isCapturing = true,
                isProcessing = false,
                lastCapturedBitmap = frame.bitmap,
                ocrBlocks = translatedBlocks,
                errorMessage = null
            )

            overlayController?.renderTranslation(translatedBlocks)
        } catch (e: Exception) {
            if (e is CancellationException) return
            _state.value = _state.value.copy(isProcessing = false, errorMessage = e.message)
        }
    }

    fun clearOverlay() {
        overlayController?.clearOverlay()
        _state.value = _state.value.copy(ocrBlocks = emptyList())
    }

    fun stop() {
        clearOverlay()
        screenshotter?.close()
        screenshotter = null
        _state.value = ScreenTranslationState()
    }
}
