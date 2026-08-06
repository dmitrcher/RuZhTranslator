package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.core.model.TranslationResult
import com.example.ruzhtranslator.engine.ocr.pipeline.SemanticTextRegion
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

data class TranslatedRegion(
    val regionId: String,
    val sourceRegion: SemanticTextRegion,
    val translatedText: String,
    val translationEngineId: String,
    val fromCache: Boolean,
    val latencyMs: Long
)

class TranslationBatcher(
    private val translationRouter: TranslationRouter
) {
    private val cache = ConcurrentHashMap<String, String>()

    suspend fun translateBatch(
        regions: List<SemanticTextRegion>,
        sourceLang: Language = Language.CHINESE_SIMPLIFIED,
        targetLang: Language = Language.RUSSIAN,
        maxConcurrency: Int = 4
    ): List<TranslatedRegion> = coroutineScope {
        if (regions.isEmpty()) return@coroutineScope emptyList()

        val tasks = regions.map { region ->
            async {
                translateRegion(region, sourceLang, targetLang)
            }
        }

        tasks.awaitAll().filterNotNull()
    }

    private suspend fun translateRegion(
        region: SemanticTextRegion,
        sourceLang: Language,
        targetLang: Language
    ): TranslatedRegion? {
        val text = region.sourceText.trim()
        if (text.isEmpty()) return null

        val activeId = translationRouter.getActiveEngineId()
        val cacheKey = generateCacheKey(text, sourceLang, targetLang, activeId)
        val cached = cache[cacheKey]

        if (cached != null) {
            return TranslatedRegion(
                regionId = region.id,
                sourceRegion = region,
                translatedText = cached,
                translationEngineId = activeId,
                fromCache = true,
                latencyMs = 0
            )
        }

        val startTime = System.currentTimeMillis()
        return try {
            val req = TranslationRequest(text, sourceLang, targetLang)
            val res = translationRouter.translate(req)
            val cleanTranslated = res.translatedText.trim()
            val finalText = if (res is TranslationResult.Failure && cleanTranslated.isEmpty()) text else cleanTranslated

            cache[cacheKey] = finalText

            TranslatedRegion(
                regionId = region.id,
                sourceRegion = region,
                translatedText = finalText,
                translationEngineId = res.engineId,
                fromCache = false,
                latencyMs = System.currentTimeMillis() - startTime
            )
        } catch (e: Exception) {
            TranslatedRegion(
                regionId = region.id,
                sourceRegion = region,
                translatedText = text,
                translationEngineId = activeId,
                fromCache = false,
                latencyMs = System.currentTimeMillis() - startTime
            )
        }
    }

    fun clearCache() {
        cache.clear()
    }

    private fun generateCacheKey(text: String, src: Language, tgt: Language, engineId: String): String {
        return "${src.name}_${tgt.name}_${engineId}_${text.hashCode()}"
    }
}
