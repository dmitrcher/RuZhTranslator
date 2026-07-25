package com.example.ruzhtranslator.engine.ocr

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock

class OcrRouter(
    private val russianOcr: MlKitRussianOcrEngine,
    private val chineseOcr: MlKitChineseOcrEngine,
    private val preprocessor: ImagePreprocessor
) {
    suspend fun recognize(bitmap: Bitmap, language: Language?): List<OcrBlock> {
        val processedBitmap = preprocessor.preprocess(bitmap)
        val engine = when (language) {
            Language.CHINESE_SIMPLIFIED, Language.CHINESE_TRADITIONAL -> chineseOcr
            else -> russianOcr
        }
        return engine.recognize(processedBitmap, language)
    }

    fun close() {
        russianOcr.close()
        chineseOcr.close()
    }
}
