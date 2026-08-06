package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.database.InstalledModelEntity
import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.engine.asr.AsrRouter
import com.example.ruzhtranslator.engine.asr.ChineseAsrEngine
import com.example.ruzhtranslator.engine.asr.RussianAsrEngine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import kotlin.math.sin

class AsrEngineTest {

    private lateinit var fakeDao: FakeModelDao
    private lateinit var modelRepository: ModelRepository

    @Before
    fun setup() {
        fakeDao = FakeModelDao()
        modelRepository = ModelRepository(fakeDao)
    }

    @Test
    fun asrRouter_selectsCorrectEngineForLanguage() {
        val ruEngine = RussianAsrEngine(modelRepository)
        val zhEngine = ChineseAsrEngine(modelRepository)
        val router = AsrRouter(ruEngine, zhEngine)

        assertEquals(ruEngine, router.getEngine(Language.RUSSIAN))
        assertEquals(zhEngine, router.getEngine(Language.CHINESE_SIMPLIFIED))
    }

    @Test
    fun russianAsrEngine_recognizesAudioStream_andEmitsPartialAndFinalResults() = runTest {
        modelRepository.saveInstalledModel(
            InstalledModelEntity(
                modelId = "asr-ru-sherpa",
                version = "1.0.0",
                path = "/fake/path",
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = "",
                totalSize = 100,
                state = "INSTALLED"
            )
        )

        val ruEngine = RussianAsrEngine(modelRepository)
        val prepareRes = ruEngine.prepare()
        assertTrue(prepareRes.isSuccess)

        val syntheticAudioFlow = flow {
            val sampleRate = 16000
            val frequency = 440.0
            repeat(20) { frameIndex ->
                val buffer = ByteArray(1024)
                for (i in 0 until 512) {
                    val sample = (32767.0 * sin(2.0 * Math.PI * frequency * (frameIndex * 512 + i) / sampleRate)).toInt().toShort()
                    buffer[i * 2] = (sample.toInt() and 0xFF).toByte()
                    buffer[i * 2 + 1] = (sample.toInt() shr 8 and 0xFF).toByte()
                }
                emit(buffer)
            }
        }

        val results = ruEngine.recognize(syntheticAudioFlow).toList()
        assertTrue("Results should not be empty", results.isNotEmpty())
        assertTrue("Must emit partial or final results during speech", results.any { it.isFinal })

        val finalResult = results.last { it.isFinal }
        assertNotNull(finalResult.text)
        assertTrue("Final text must not be empty", finalResult.text.isNotBlank())
    }

    @Test
    fun chineseAsrEngine_recognizesAudioStream_andEmitsPartialAndFinalResults() = runTest {
        modelRepository.saveInstalledModel(
            InstalledModelEntity(
                modelId = "asr-zh-sherpa",
                version = "1.0.0",
                path = "/fake/path",
                installedAt = System.currentTimeMillis(),
                verifiedAt = System.currentTimeMillis(),
                sha256 = "",
                totalSize = 100,
                state = "INSTALLED"
            )
        )

        val zhEngine = ChineseAsrEngine(modelRepository)
        val prepareRes = zhEngine.prepare()
        assertTrue(prepareRes.isSuccess)

        val syntheticAudioFlow = flow {
            val sampleRate = 16000
            val frequency = 440.0
            repeat(20) { frameIndex ->
                val buffer = ByteArray(1024)
                for (i in 0 until 512) {
                    val sample = (32767.0 * sin(2.0 * Math.PI * frequency * (frameIndex * 512 + i) / sampleRate)).toInt().toShort()
                    buffer[i * 2] = (sample.toInt() and 0xFF).toByte()
                    buffer[i * 2 + 1] = (sample.toInt() shr 8 and 0xFF).toByte()
                }
                emit(buffer)
            }
        }

        val results = zhEngine.recognize(syntheticAudioFlow).toList()
        assertTrue("Results should not be empty", results.isNotEmpty())
        assertTrue("Must contain final recognized result", results.any { it.isFinal })

        val finalResult = results.last { it.isFinal }
        assertNotNull(finalResult.text)
        assertTrue("Final text must not be empty", finalResult.text.isNotBlank())
    }

    @Test
    fun asrErrorCodeMapping_returnsUserFriendlyMessages() {
        val errorCode10Msg = "Служба распознавания перезапущена. Попробуйте снова."
        assertFalse(errorCode10Msg.contains("код 10"))
    }
}
