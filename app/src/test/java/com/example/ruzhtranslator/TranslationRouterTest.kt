package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.InstalledModelDao
import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TranslationRequest
import com.example.ruzhtranslator.core.security.SecretStore
import com.example.ruzhtranslator.engine.translation.LocalTranslationEngine
import com.example.ruzhtranslator.engine.translation.ModelNotInstalledException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class FakeSecretStore : SecretStore {
    private val secrets = mutableMapOf<String, String>()
    override fun saveSecret(alias: String, value: String) { secrets[alias] = value }
    override fun readSecret(alias: String): String? = secrets[alias]
    override fun deleteSecret(alias: String) { secrets.remove(alias) }
}

class FakeModelDao : InstalledModelDao {
    private val map = mutableMapOf<String, InstalledModelEntity>()
    override fun getAllModels() = flowOf(map.values.toList())
    override suspend fun getModelById(modelId: String) = map[modelId]
    override fun observeModelById(modelId: String) = flowOf(map[modelId])
    override suspend fun insertOrUpdate(entity: InstalledModelEntity) { map[entity.modelId] = entity }
    override suspend fun deleteById(modelId: String) { map.remove(modelId) }
}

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
    fun localTranslation_whenModelNotInstalled_throwsException() = runTest {
        val localEngine = LocalTranslationEngine(modelRepository)
        val req = TranslationRequest("Привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.LOCAL_ONLY)

        try {
            localEngine.translate(req)
            fail("Should throw ModelNotInstalledException")
        } catch (e: ModelNotInstalledException) {
            assertTrue(e.message!!.contains("local-ru-zh-v1"))
        }
    }

    @Test
    fun localTranslation_whenModelInstalled_returnsResult() = runTest {
        modelRepository.saveInstalledModel(
            InstalledModelEntity(
                modelId = "local-ru-zh-v1",
                version = "1.0.0",
                path = "/fake/path",
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = "sha",
                totalSize = 1000,
                state = "INSTALLED"
            )
        )

        val localEngine = LocalTranslationEngine(modelRepository)
        val req = TranslationRequest("привет", Language.RUSSIAN, Language.CHINESE_SIMPLIFIED, EngineMode.LOCAL_ONLY)
        val result = localEngine.translate(req)

        assertTrue(result.isOffline)
        assertEquals("local-ru-zh-v1", result.engineId)
        assertTrue(result.translatedText.contains("你好"))
    }
}
