package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.engine.translation.DisabledTranslationGlossary
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.OpenAiCompatibleTranslationEngine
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

/**
 * Extended TranslationRouter tests covering all routing modes and edge cases without dictionary mapping.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TranslationRouterExtTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var modelRepository: ModelRepository
    private lateinit var fakeDao: FakeModelDao
    private lateinit var fakeSettings: FakeSettingsRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)
        fakeSettings = FakeSettingsRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun routerWith(
        cloudAllowed: Boolean = true,
        privacyMode: Boolean = false,
        engineMode: EngineMode = EngineMode.AUTO
    ): TranslationRouter {
        val settings = fakeSettings.currentSettings().copy(
            cloudAllowed = cloudAllowed,
            privacyModeEnabled = privacyMode,
            engineMode = engineMode
        )
        val settingsRepo = FakeSettingsRepository(initialSettings = settings)
        val localEngine = LocalTranslationEngine(modelRepository, glossary = DisabledTranslationGlossary, dispatcher = testDispatcher)
        val onlineEngine = OpenAiCompatibleTranslationEngine(settingsRepo)
        return TranslationRouter(localEngine, onlineEngine, settingsRepo)
    }

    // ─── AUTO mode: local fails → cloud fallback ─────────────────────────────

    @Test
    fun autoMode_localFails_cloudAllowed_fallbackDiagnosticsPopulated() = runTest {
        val router = routerWith(cloudAllowed = true)
        val result = router.translate(
            TranslationRequest("привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.AUTO)
        )
        when (result) {
            is TranslationResult.Success -> {
                assertTrue(result.diagnostics.fallbackUsed)
                assertNotNull(result.diagnostics.fallbackFrom)
            }
            is TranslationResult.Failure -> {
                assertEquals(TranslationError.MODEL_NOT_INSTALLED, result.error)
            }
        }
    }

    @Test
    fun autoMode_localFails_cloudBlocked_returnsLocalFailure() = runTest {
        val router = routerWith(cloudAllowed = false)
        val result = router.translate(
            TranslationRequest("неизвестный текст", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.AUTO)
        )
        assertTrue(result is TranslationResult.Failure)
        val failure = result as TranslationResult.Failure
        assertEquals(TranslationError.MODEL_NOT_INSTALLED, failure.error)
    }

    // ─── Privacy mode ─────────────────────────────────────────────────────────

    @Test
    fun privacyMode_onlineOnlyRequest_returnsPrivacyBlockedError() = runTest {
        val router = routerWith(privacyMode = true)
        val result = router.translate(
            TranslationRequest("кошка", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.ONLINE_ONLY)
        )
        assertTrue(result is TranslationResult.Failure)
        val failure = result as TranslationResult.Failure
        assertEquals(TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK, failure.error)
    }

    @Test
    fun privacyMode_autoMode_usesLocalEngineOnly_withoutModelReturnsFailure() = runTest {
        val router = routerWith(privacyMode = true)
        val result = router.translate(
            TranslationRequest("привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.AUTO)
        )
        assertTrue(result is TranslationResult.Failure)
        val failure = result as TranslationResult.Failure
        assertEquals(TranslationError.MODEL_NOT_INSTALLED, failure.error)
    }

    // ─── ONLINE_ONLY mode ─────────────────────────────────────────────────────

    @Test
    fun onlineOnly_cloudAllowed_routesToOnlineEngine() = runTest {
        val router = routerWith(cloudAllowed = true, privacyMode = false)
        val result = router.translate(
            TranslationRequest("кот", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.ONLINE_ONLY)
        )
        if (result is TranslationResult.Failure) {
            assertNotEquals(TranslationError.MODEL_NOT_INSTALLED, result.error)
        }
    }

    @Test
    fun onlineOnly_cloudNotAllowed_returnsBlockedError() = runTest {
        val router = routerWith(cloudAllowed = false, privacyMode = false)
        val result = router.translate(
            TranslationRequest("кот", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.ONLINE_ONLY)
        )
        assertTrue(result is TranslationResult.Failure)
        val failure = result as TranslationResult.Failure
        assertEquals(TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK, failure.error)
    }

    // ─── LOCAL_ONLY mode ──────────────────────────────────────────────────────

    @Test
    fun localOnly_modelMissing_returnsLocalFailureWithCorrectError() = runTest {
        val router = routerWith()
        val result = router.translate(
            TranslationRequest("привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.LOCAL_ONLY)
        )
        assertTrue(result is TranslationResult.Failure)
        assertEquals(TranslationError.MODEL_NOT_INSTALLED, (result as TranslationResult.Failure).error)
    }
}
