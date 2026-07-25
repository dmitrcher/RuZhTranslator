package com.example.ruzhtranslator.engine.ocr

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock
import com.example.ruzhtranslator.engine.ocr.geometry.OcrLine

interface OcrEngine {
    val id: String
    fun supports(language: Language): Boolean
    suspend fun recognize(bitmap: Bitmap, expectedLanguage: Language?): List<OcrBlock>
    suspend fun recognizeLines(bitmap: Bitmap, expectedLanguage: Language?): List<OcrLine> = emptyList()
    fun close()
}
