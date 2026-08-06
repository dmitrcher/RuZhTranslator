package com.example.ruzhtranslator.core.scope

import com.example.ruzhtranslator.core.resource.CloseableRegistry
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import com.example.ruzhtranslator.engine.ocr.OcrRouter
import com.example.ruzhtranslator.feature.screen.ScreenTranslationCoordinator
import com.example.ruzhtranslator.feature.voice.VoiceTranslationCoordinator

class TranslationSessionScope(
    val registry: CloseableRegistry = CloseableRegistry(),
    val translationRouter: TranslationRouter
) : AutoCloseable {
    override fun close() {
        registry.close()
    }
}

class VoiceSessionScope(
    val registry: CloseableRegistry = CloseableRegistry(),
    val voiceCoordinator: VoiceTranslationCoordinator
) : AutoCloseable {
    override fun close() {
        registry.close()
    }
}

class OverlaySessionScope(
    val registry: CloseableRegistry = CloseableRegistry(),
    val ocrRouter: OcrRouter,
    val screenTranslationCoordinator: ScreenTranslationCoordinator
) : AutoCloseable {
    override fun close() {
        registry.close()
    }
}
