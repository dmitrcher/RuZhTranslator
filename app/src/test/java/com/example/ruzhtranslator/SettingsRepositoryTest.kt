package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.settings.UserSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [FakeSettingsRepository] (which mirrors [SettingsRepository] behaviour).
 *
 * Since the real SettingsRepository requires an Android DataStore (which is not
 * available in JVM unit tests), these tests exercise all update operations via
 * the FakeSettingsRepository from TestHelpers.kt. The test assertions verify:
 *
 * - Default values match [UserSettings] defaults
 * - updateSourceLanguage() emits new value
 * - updateTargetLanguage() emits new value
 * - updateEngineMode() emits new value
 * - swapLanguages() exchanges source and target
 * - updatePrivacyMode() emits correct boolean
 * - updateCloudAllowed() emits correct boolean
 */
class SettingsRepositoryTest {

    private lateinit var repo: FakeSettingsRepository

    @Before
    fun setup() {
        repo = FakeSettingsRepository()
    }

    @Test
    fun defaultSettings_sourceLanguage_isRussian() = runTest {
        val settings = repo.settingsFlow.first()
        assertEquals(Language.RUSSIAN, settings.sourceLanguage)
    }

    @Test
    fun defaultSettings_targetLanguage_isChineseSimplified() = runTest {
        val settings = repo.settingsFlow.first()
        assertEquals(Language.CHINESE_SIMPLIFIED, settings.targetLanguage)
    }

    @Test
    fun defaultSettings_engineMode_isAuto() = runTest {
        val settings = repo.settingsFlow.first()
        assertEquals(EngineMode.AUTO, settings.engineMode)
    }

    @Test
    fun defaultSettings_privacyMode_isFalse() = runTest {
        val settings = repo.settingsFlow.first()
        assertFalse(settings.privacyModeEnabled)
    }

    @Test
    fun defaultSettings_cloudAllowed_isTrue() = runTest {
        val settings = repo.settingsFlow.first()
        assertTrue(settings.cloudAllowed)
    }

    @Test
    fun updateSourceLanguage_emitsUpdatedValue() = runTest {
        repo.updateSourceLanguage(Language.CHINESE_SIMPLIFIED)
        val settings = repo.settingsFlow.first()
        assertEquals(Language.CHINESE_SIMPLIFIED, settings.sourceLanguage)
    }

    @Test
    fun updateTargetLanguage_emitsUpdatedValue() = runTest {
        repo.updateTargetLanguage(Language.RUSSIAN)
        val settings = repo.settingsFlow.first()
        assertEquals(Language.RUSSIAN, settings.targetLanguage)
    }

    @Test
    fun updateEngineMode_localOnly_emitsLocalOnly() = runTest {
        repo.updateEngineMode(EngineMode.LOCAL_ONLY)
        val settings = repo.settingsFlow.first()
        assertEquals(EngineMode.LOCAL_ONLY, settings.engineMode)
    }

    @Test
    fun updateEngineMode_onlineOnly_emitsOnlineOnly() = runTest {
        repo.updateEngineMode(EngineMode.ONLINE_ONLY)
        val settings = repo.settingsFlow.first()
        assertEquals(EngineMode.ONLINE_ONLY, settings.engineMode)
    }

    @Test
    fun swapLanguages_exchangesSourceAndTarget() = runTest {
        // Start: RU → ZH
        val before = repo.settingsFlow.first()
        assertEquals(Language.RUSSIAN, before.sourceLanguage)
        assertEquals(Language.CHINESE_SIMPLIFIED, before.targetLanguage)

        repo.swapLanguages()

        val after = repo.settingsFlow.first()
        assertEquals(Language.CHINESE_SIMPLIFIED, after.sourceLanguage)
        assertEquals(Language.RUSSIAN, after.targetLanguage)
    }

    @Test
    fun swapLanguages_calledTwice_restoresToOriginal() = runTest {
        repo.swapLanguages()
        repo.swapLanguages()
        val settings = repo.settingsFlow.first()
        assertEquals(Language.RUSSIAN, settings.sourceLanguage)
        assertEquals(Language.CHINESE_SIMPLIFIED, settings.targetLanguage)
    }

    @Test
    fun updatePrivacyMode_true_emitsTrue() = runTest {
        repo.updatePrivacyMode(true)
        assertTrue(repo.settingsFlow.first().privacyModeEnabled)
    }

    @Test
    fun updatePrivacyMode_false_emitsFalse() = runTest {
        repo.updatePrivacyMode(true)
        repo.updatePrivacyMode(false)
        assertFalse(repo.settingsFlow.first().privacyModeEnabled)
    }

    @Test
    fun updateCloudAllowed_false_emitsFalse() = runTest {
        repo.updateCloudAllowed(false)
        assertFalse(repo.settingsFlow.first().cloudAllowed)
    }

    @Test
    fun updateCloudAllowed_true_emitsTrue() = runTest {
        repo.updateCloudAllowed(false)
        repo.updateCloudAllowed(true)
        assertTrue(repo.settingsFlow.first().cloudAllowed)
    }

    @Test
    fun updateLanguages_atomically_setsBothLanguages() = runTest {
        repo.updateLanguages(Language.CHINESE_SIMPLIFIED, Language.RUSSIAN)
        val settings = repo.settingsFlow.first()
        assertEquals(Language.CHINESE_SIMPLIFIED, settings.sourceLanguage)
        assertEquals(Language.RUSSIAN, settings.targetLanguage)
    }
}
