package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TranslationRouterTest {

    private lateinit var secretStore: FakeSecretStore
    private lateinit var modelRepository: ModelRepository
    private lateinit var fakeDao: FakeModelDao

    @Before
    fun setup() {
        secretStore = FakeSecretStore()
        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)
    }

    @Test
    fun localTranslation_whenModelNotInstalled_returnsFailureResult() = runTest {
        val localEngine = LocalTranslationEngine(modelRepository)
        val req = TranslationRequest("Привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.LOCAL_ONLY)

        val result = localEngine.translate(req)

        assertTrue(result is TranslationResult.Failure)
        val failure = result as TranslationResult.Failure
        assertEquals(TranslationError.MODEL_NOT_INSTALLED, failure.error)
        assertEquals(TranslationBackend.NONE, failure.diagnostics.selectedBackend)
    }

    @Test
    fun localTranslation_withoutModel_neverReturnsDictionaryPrototype() = runTest {
        val localEngine = LocalTranslationEngine(modelRepository)
        val req = TranslationRequest("привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.LOCAL_ONLY)

        val result = localEngine.translate(req)

        assertTrue(result is TranslationResult.Failure)
        val failure = result as TranslationResult.Failure
        assertEquals(TranslationError.MODEL_NOT_INSTALLED, failure.error)
        assertEquals(TranslationBackend.NONE, failure.diagnostics.selectedBackend)
    }
}
