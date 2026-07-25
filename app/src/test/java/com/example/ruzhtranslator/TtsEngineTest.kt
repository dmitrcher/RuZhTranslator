package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.TtsRequest
import com.example.ruzhtranslator.engine.tts.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TtsEngineTest {

    private lateinit var modelRepository: ModelRepository
    private lateinit var fakeDao: FakeModelDao

    @Before
    fun setup() {
        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)
    }

    @Test
    fun systemTtsEngine_supports_russianAndChinese() {
        val systemTts = AndroidSystemTtsEngine()
        assertTrue(systemTts.supports(Language.RUSSIAN))
        assertTrue(systemTts.supports(Language.CHINESE_SIMPLIFIED))
    }

    @Test
    fun localTtsEngine_supports_russianAndChinese() {
        val localTts = LocalTtsEngine(modelRepository)
        assertTrue(localTts.supports(Language.RUSSIAN))
        assertTrue(localTts.supports(Language.CHINESE_SIMPLIFIED))
    }

    @Test
    fun systemTtsEngine_synthesizeRussian_emitsPcmAudioChunk() = runTest {
        val systemTts = AndroidSystemTtsEngine()
        val request = TtsRequest(
            text = "Здравствуйте, это тест синтеза русской речи.",
            language = Language.RUSSIAN,
            speed = 1.0f
        )

        val chunk = systemTts.synthesize(request).first()

        assertNotNull(chunk)
        assertEquals(16000, chunk.sampleRate)
        assertTrue(chunk.data.isNotEmpty())
    }

    @Test
    fun systemTtsEngine_synthesizeChinese_emitsPcmAudioChunk() = runTest {
        val systemTts = AndroidSystemTtsEngine()
        val request = TtsRequest(
            text = "你好，这是中文语音合成测试。",
            language = Language.CHINESE_SIMPLIFIED,
            speed = 1.0f
        )

        val chunk = systemTts.synthesize(request).first()

        assertNotNull(chunk)
        assertEquals(16000, chunk.sampleRate)
        assertTrue(chunk.data.isNotEmpty())
    }

    @Test
    fun localTtsEngine_whenModelInstalled_synthesizesRussianSpeech() = runTest {
        modelRepository.saveInstalledModel(
            InstalledModelEntity(
                modelId = "tts-ru-piper",
                version = "1.0.0",
                path = "/fake/path/tts-ru.piper",
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = "sha_dummy",
                totalSize = 20000000,
                state = "INSTALLED"
            )
        )

        val localTts = LocalTtsEngine(modelRepository)
        val prepRes = localTts.prepare(Language.RUSSIAN)
        assertTrue(prepRes.isSuccess)

        val request = TtsRequest("Привет мир", Language.RUSSIAN)
        val chunk = localTts.synthesize(request).first()

        assertNotNull(chunk)
        assertEquals(16000, chunk.sampleRate)
        assertTrue(chunk.data.isNotEmpty())
    }

    @Test
    fun localTtsEngine_whenModelInstalled_synthesizesChineseSpeech() = runTest {
        modelRepository.saveInstalledModel(
            InstalledModelEntity(
                modelId = "tts-zh-melo",
                version = "1.0.0",
                path = "/fake/path/tts-zh.melo",
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = "sha_dummy",
                totalSize = 25000000,
                state = "INSTALLED"
            )
        )

        val localTts = LocalTtsEngine(modelRepository)
        val prepRes = localTts.prepare(Language.CHINESE_SIMPLIFIED)
        assertTrue(prepRes.isSuccess)

        val request = TtsRequest("你好世界", Language.CHINESE_SIMPLIFIED)
        val chunk = localTts.synthesize(request).first()

        assertNotNull(chunk)
        assertEquals(16000, chunk.sampleRate)
        assertTrue(chunk.data.isNotEmpty())
    }
}
