package com.example.ruzhtranslator

import android.content.ContextWrapper
import com.example.ruzhtranslator.core.database.InstalledModelDao
import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.TranslationHistoryDao
import com.example.ruzhtranslator.core.database.TranslationHistoryEntity
import com.example.ruzhtranslator.core.database.TranslationHistoryRepository
import com.example.ruzhtranslator.core.model.*
import com.example.ruzhtranslator.core.security.SecretStore
import com.example.ruzhtranslator.core.settings.SettingsRepository
import com.example.ruzhtranslator.core.settings.UserSettings
import com.example.ruzhtranslator.engine.tts.TtsCoordinator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

// ---------------------------------------------------------------------------
// Shared fake / stub infrastructure for all unit tests.
// These classes must NOT be used in production code.
// ---------------------------------------------------------------------------

/** Minimal context stand-in that avoids requiring an Android runtime. */
class FakeContext : ContextWrapper(null)

/** In-memory SecretStore for tests. */
class FakeSecretStore : SecretStore {
    private val secrets = mutableMapOf<String, String>()
    override fun saveSecret(alias: String, value: String) { secrets[alias] = value }
    override fun readSecret(alias: String): String? = secrets[alias]
    override fun deleteSecret(alias: String) { secrets.remove(alias) }
}

/** In-memory DAO backed by a plain MutableMap. */
class FakeModelDao : InstalledModelDao {
    private val map = mutableMapOf<String, InstalledModelEntity>()
    override fun getAllModels() = flowOf(map.values.toList())
    override suspend fun getModelById(modelId: String) = map[modelId]
    override fun observeModelById(modelId: String) = flowOf(map[modelId])
    override suspend fun insertOrUpdate(entity: InstalledModelEntity) { map[entity.modelId] = entity }
    override suspend fun deleteById(modelId: String) { map.remove(modelId) }
}

/** In-memory translation history DAO. */
class TestHistoryDao : TranslationHistoryDao {
    val items = mutableListOf<TranslationHistoryEntity>()
    override fun getAllHistory(): Flow<List<TranslationHistoryEntity>> = flowOf(items)
    override fun getFavorites(): Flow<List<TranslationHistoryEntity>> = flowOf(items.filter { it.favorite })
    override suspend fun insert(entity: TranslationHistoryEntity): Long {
        items.add(entity)
        return items.size.toLong()
    }
    override suspend fun setFavorite(id: Long, isFavorite: Boolean) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx >= 0) items[idx] = items[idx].copy(favorite = isFavorite)
    }
    override suspend fun deleteById(id: Long) {
        items.removeAll { it.id == id }
    }
    override suspend fun clearAll() {
        items.clear()
    }
}

/**
 * Fake SettingsRepository that stores settings in a MutableStateFlow so tests
 * can call the update functions and immediately observe effects.
 */
class FakeSettingsRepository(
    initialSettings: UserSettings = UserSettings()
) : SettingsRepository(
    context = FakeContext(),
    secretStore = FakeSecretStore()
) {
    private val _state = MutableStateFlow(initialSettings)
    override val settingsFlow: Flow<UserSettings> = _state

    override suspend fun updateEngineMode(mode: EngineMode) {
        _state.value = _state.value.copy(engineMode = mode)
    }

    override suspend fun updatePrivacyMode(enabled: Boolean) {
        _state.value = _state.value.copy(privacyModeEnabled = enabled)
    }

    override suspend fun updateSourceLanguage(lang: Language) {
        _state.value = _state.value.copy(sourceLanguage = lang)
    }

    override suspend fun updateTargetLanguage(lang: Language) {
        _state.value = _state.value.copy(targetLanguage = lang)
    }

    override suspend fun updateLanguages(sourceLang: Language, targetLang: Language) {
        _state.value = _state.value.copy(sourceLanguage = sourceLang, targetLanguage = targetLang)
    }

    override suspend fun updateCloudAllowed(allowed: Boolean) {
        _state.value = _state.value.copy(cloudAllowed = allowed)
    }

    override suspend fun swapLanguages() {
        val src = _state.value.sourceLanguage
        val tgt = _state.value.targetLanguage
        _state.value = _state.value.copy(sourceLanguage = tgt, targetLanguage = src)
    }

    /** Expose current in-memory settings for assertion convenience. */
    fun currentSettings(): UserSettings = _state.value
}

/** No-op TTS coordinator for view-model unit tests. */
class FakeTtsCoordinator : TtsCoordinator() {
    override fun speakTranslatedText(text: String, language: Language) {}
    override fun stop() {}
}

/** Creates an in-memory TranslationHistoryRepository backed by a TestHistoryDao. */
fun fakeHistoryRepository(): TranslationHistoryRepository =
    TranslationHistoryRepository(TestHistoryDao())
