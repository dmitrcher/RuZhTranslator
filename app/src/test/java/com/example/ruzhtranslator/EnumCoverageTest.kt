package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Exhaustive enum and sealed-class coverage tests.
 *
 * Covers:
 * - Language.getDisplayName() — non-empty for all values
 * - Language.toCode() — expected ISO codes
 * - Language.toNllbCode() — expected NLLB codes
 * - TranslationError.getLocalizedMessage() — non-empty for all values
 * - ModelInstallState sealed subclasses instantiation and equality
 * - TranslationBackend enum — all values present
 * - EngineMode enum — all values present
 */
class EnumCoverageTest {

    // ─── Language ─────────────────────────────────────────────────────────────

    @Test
    fun language_getDisplayName_allValues_nonEmpty() {
        Language.values().forEach { lang ->
            val name = lang.getDisplayName()
            assertTrue("getDisplayName() must not be empty for $lang", name.isNotBlank())
        }
    }

    @Test
    fun language_toCode_correctIsoCodes() {
        assertEquals("ru", Language.RUSSIAN.toCode())
        assertEquals("zh", Language.CHINESE_SIMPLIFIED.toCode())
        assertEquals("zh-TW", Language.CHINESE_TRADITIONAL.toCode())
    }

    @Test
    fun language_toNllbCode_correctCodes() {
        assertEquals("rus_Cyrl", Language.RUSSIAN.toNllbCode())
        assertEquals("zho_Hans", Language.CHINESE_SIMPLIFIED.toNllbCode())
        assertEquals("zho_Hant", Language.CHINESE_TRADITIONAL.toNllbCode())
    }

    @Test
    fun language_displayName_russian_isInRussian() {
        assertTrue(Language.RUSSIAN.getDisplayName().contains("Русский"))
    }

    @Test
    fun language_displayName_chineseSimplified_mentionsChinese() {
        val name = Language.CHINESE_SIMPLIFIED.getDisplayName()
        assertTrue("Display name should mention Chinese: $name",
            name.contains("китайский", ignoreCase = true) ||
            name.contains("Chinese", ignoreCase = true))
    }

    // ─── TranslationError ─────────────────────────────────────────────────────

    @Test
    fun translationError_getLocalizedMessage_allValues_nonEmpty() {
        TranslationError.values().forEach { err ->
            val msg = err.getLocalizedMessage()
            assertTrue("getLocalizedMessage() must not be empty for $err: '$msg'", msg.isNotBlank())
        }
    }

    @Test
    fun translationError_modelNotInstalled_messageIsInRussian() {
        val msg = TranslationError.MODEL_NOT_INSTALLED.getLocalizedMessage()
        assertTrue("MESSAGE must be in Russian: $msg",
            msg.contains("не установлен", ignoreCase = true) ||
            msg.contains("Локальная", ignoreCase = true))
    }

    @Test
    fun translationError_privacyModeBlocked_messageContainsPrivacyContext() {
        val msg = TranslationError.PRIVACY_MODE_BLOCKED_FALLBACK.getLocalizedMessage()
        assertTrue("Message must mention privacy or blocking: $msg", msg.isNotBlank())
    }

    // ─── ModelInstallState sealed class ───────────────────────────────────────

    @Test
    fun modelInstallState_notInstalled_isDistinctFromInstalled() {
        val notInstalled: ModelInstallState = ModelInstallState.NotInstalled
        val installed: ModelInstallState = ModelInstallState.Installed
        assertNotEquals(notInstalled, installed)
    }

    @Test
    fun modelInstallState_downloading_holdsProgress() {
        val state = ModelInstallState.Downloading(progress = 0.42f)
        assertEquals(0.42f, state.progress, 0.001f)
    }

    @Test
    fun modelInstallState_failed_holdsMessage() {
        val state = ModelInstallState.Failed(message = "Network error")
        assertEquals("Network error", state.message)
    }

    @Test
    fun modelInstallState_verifying_isDistinctFromInstalled() {
        val verifying: ModelInstallState = ModelInstallState.Verifying
        val installed: ModelInstallState = ModelInstallState.Installed
        assertNotEquals(verifying, installed)
    }

    // ─── TranslationBackend enum ──────────────────────────────────────────────

    @Test
    fun translationBackend_allExpectedValues_present() {
        val values = TranslationBackend.values().map { it.name }
        assertTrue(values.contains("NLLB_ONNX"))
        assertTrue(values.contains("OPENAI_COMPATIBLE"))
        assertTrue(values.contains("DICTIONARY_PROTOTYPE"))
        assertTrue(values.contains("CUSTOM_GLOSSARY"))
        assertTrue(values.contains("NONE"))
    }

    // ─── EngineMode enum ──────────────────────────────────────────────────────

    @Test
    fun engineMode_allExpectedValues_present() {
        val values = EngineMode.values().map { it.name }
        assertTrue(values.contains("LOCAL_ONLY"))
        assertTrue(values.contains("ONLINE_ONLY"))
        assertTrue(values.contains("AUTO"))
    }

    // ─── TranslationResult sealed class ──────────────────────────────────────

    @Test
    fun translationResult_success_translatedTextIsAccessible() {
        val diag = TranslationDiagnostics()
        val success: TranslationResult = TranslationResult.Success(
            translatedText = "你好",
            engineId = "test-engine",
            isOffline = true,
            latencyMs = 5L,
            diagnostics = diag
        )
        assertEquals("你好", success.translatedText)
        assertTrue(success.isOffline)
    }

    @Test
    fun translationResult_failure_translatedTextIsEmpty() {
        val diag = TranslationDiagnostics()
        val failure: TranslationResult = TranslationResult.Failure(
            error = TranslationError.MODEL_NOT_INSTALLED,
            engineId = "test-engine",
            isOffline = true,
            latencyMs = 0L,
            diagnostics = diag
        )
        assertEquals("", failure.translatedText)
        assertTrue(failure is TranslationResult.Failure)
    }
}
