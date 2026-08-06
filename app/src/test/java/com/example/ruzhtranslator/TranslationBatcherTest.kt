package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryPoint
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryQuad
import com.example.ruzhtranslator.engine.ocr.geometry.GeometryRect
import com.example.ruzhtranslator.engine.ocr.geometry.WritingDirection
import com.example.ruzhtranslator.engine.ocr.pipeline.SemanticRegionType
import com.example.ruzhtranslator.engine.ocr.pipeline.SemanticTextRegion
import com.example.ruzhtranslator.engine.translation.DisabledTranslationGlossary
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
import com.example.ruzhtranslator.engine.translation.TranslationBatcher
import com.example.ruzhtranslator.engine.translation.TranslationRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

import com.example.ruzhtranslator.core.settings.UserSettings

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationBatcherTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var batcher: TranslationBatcher
    private lateinit var router: TranslationRouter

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val fakeDao = FakeModelDao()
        val modelRepository = ModelRepository(fakeDao)
        val fakeSettings = FakeSettingsRepository(initialSettings = UserSettings(privacyModeEnabled = true))
        val localEngine = LocalTranslationEngine(modelRepository, glossary = DisabledTranslationGlossary, dispatcher = testDispatcher)
        val onlineEngine = OpenAiCompatibleTranslationEngine(fakeSettings)
        router = TranslationRouter(localEngine, onlineEngine, fakeSettings)
        batcher = TranslationBatcher(router)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeRegion(id: String, text: String): SemanticTextRegion {
        val quad = GeometryQuad(
            topLeft = GeometryPoint(0f, 0f),
            topRight = GeometryPoint(100f, 0f),
            bottomRight = GeometryPoint(100f, 30f),
            bottomLeft = GeometryPoint(0f, 30f)
        )
        val bounds = GeometryRect(0f, 0f, 100f, 30f)
        return SemanticTextRegion(
            id = id,
            sourceLines = emptyList(),
            sourceText = text,
            polygon = quad,
            normalizedPolygon = quad,
            bounds = bounds,
            normalizedBounds = bounds,
            angleDegrees = 0f,
            writingDirection = WritingDirection.HORIZONTAL,
            regionType = SemanticRegionType.SINGLE_LINE_UI,
            groupingConfidence = 1.0f
        )
    }

    @Test
    fun batcher_emptyRegions_returnsEmptyList() = runTest {
        val result = batcher.translateBatch(emptyList())
        assertTrue("Empty input should produce empty output", result.isEmpty())
    }

    @Test
    fun batcher_singleRegion_uninstalledModel_returnsSourceText() = runTest {
        val regions = listOf(makeRegion("r1", "你好"))
        val result = batcher.translateBatch(
            regions,
            sourceLang = Language.CHINESE_SIMPLIFIED,
            targetLang = Language.RUSSIAN
        )
        assertEquals(1, result.size)
        val translated = result.first()
        assertEquals("r1", translated.regionId)
        assertFalse(translated.fromCache)
        assertEquals("你好", translated.translatedText)
    }

    @Test
    fun batcher_multipleRegions_processed() = runTest {
        val regions = listOf(
            makeRegion("r1", "水"),
            makeRegion("r2", "书"),
            makeRegion("r3", "门")
        )
        val result = batcher.translateBatch(
            regions,
            sourceLang = Language.CHINESE_SIMPLIFIED,
            targetLang = Language.RUSSIAN
        )
        assertEquals(3, result.size)
        val ids = result.map { it.regionId }.toSet()
        assertTrue(ids.containsAll(listOf("r1", "r2", "r3")))
    }

    @Test
    fun batcher_cacheHit_secondCallReturnsCachedResult() = runTest {
        val regions = listOf(makeRegion("r1", "马"))

        val first = batcher.translateBatch(
            regions,
            sourceLang = Language.CHINESE_SIMPLIFIED,
            targetLang = Language.RUSSIAN
        )
        assertFalse("First call should NOT be from cache", first.first().fromCache)

        val second = batcher.translateBatch(
            regions,
            sourceLang = Language.CHINESE_SIMPLIFIED,
            targetLang = Language.RUSSIAN
        )
        assertTrue("Second call with same text should be from cache", second.first().fromCache)
        assertEquals(first.first().translatedText, second.first().translatedText)
    }

    @Test
    fun batcher_clearCache_subsequentCallIsNotFromCache() = runTest {
        val regions = listOf(makeRegion("r1", "水"))

        batcher.translateBatch(regions, Language.CHINESE_SIMPLIFIED, Language.RUSSIAN)
        batcher.clearCache()

        val afterClear = batcher.translateBatch(regions, Language.CHINESE_SIMPLIFIED, Language.RUSSIAN)
        assertFalse("After clearCache, the result should NOT be from cache", afterClear.first().fromCache)
    }

    @Test
    fun batcher_blankSourceText_regionIsSkipped() = runTest {
        val regions = listOf(
            makeRegion("blank", "   "),
            makeRegion("real", "猫")
        )
        val result = batcher.translateBatch(
            regions,
            sourceLang = Language.CHINESE_SIMPLIFIED,
            targetLang = Language.RUSSIAN
        )
        assertEquals(1, result.size)
        assertEquals("real", result.first().regionId)
    }
}
