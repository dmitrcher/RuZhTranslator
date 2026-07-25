package com.example.ruzhtranslator.engine.ocr

import android.graphics.Bitmap
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.OcrBlock

interface OcrEngine {
    val id: String
    fun supports(language: Language): Boolean
    suspend fun recognize(bitmap: Bitmap, expectedLanguage: Language?): List<OcrBlock>
    fun close()
}
