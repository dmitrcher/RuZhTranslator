package com.example.ruzhtranslator.engine.ocr

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock
import com.example.ruzhtranslator.engine.ocr.geometry.OcrLine

class OcrRouter(
    private val russianOcr: MlKitRussianOcrEngine,
    private val chineseOcr: MlKitChineseOcrEngine,
    private val preprocessor: ImagePreprocessor
) {
    suspend fun recognize(bitmap: Bitmap, language: Language?): List<OcrBlock> {
        val processedBitmap = preprocessor.preprocess(bitmap)
        val engine = selectEngine(language)
        return engine.recognize(processedBitmap, language)
    }

    suspend fun recognizeLines(bitmap: Bitmap, language: Language?): List<OcrLine> {
        val processedBitmap = preprocessor.preprocess(bitmap)
        val engine = selectEngine(language)
        return engine.recognizeLines(processedBitmap, language)
    }

    private fun selectEngine(language: Language?): OcrEngine {
        return when (language) {
            Language.CHINESE_SIMPLIFIED, Language.CHINESE_TRADITIONAL -> chineseOcr
            else -> russianOcr
        }
    }

    fun close() {
        russianOcr.close()
        chineseOcr.close()
    }
}
