package com.example.ruzhtranslator

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ruzhtranslator.engine.tts.AudioPlayer
import com.example.ruzhtranslator.engine.tts.DiagnosticLog
import com.example.ruzhtranslator.engine.tts.MeloTtsBackend
import com.example.ruzhtranslator.engine.tts.ModelManager
import com.example.ruzhtranslator.engine.tts.PiperTtsBackend
import com.example.ruzhtranslator.engine.tts.TtsBackend
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Physical-device tests for production Piper and Melo ONNX TTS backends and AudioTrack.
 */
@RunWith(AndroidJUnit4::class)
class HardwareTtsMatrixTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    companion object {
        const val PIPER_TEXT = "Привет. Это проверка локального синтеза речи Piper на устройстве Android."
        const val MELO_TEXT = "这是一个在安卓设备上运行的本地语音合成测试。"
    }

    private data class Rig(
        val log: DiagnosticLog,
        val piper: PiperTtsBackend,
        val melo: MeloTtsBackend,
        val player: AudioPlayer,
    ) {
        fun release() {
            player.release()
            piper.release()
            melo.release()
        }
    }

    private fun createRig(): Rig {
        val log = DiagnosticLog(context)
        val manager = ModelManager(context, log)
        return Rig(
            log = log,
            piper = PiperTtsBackend(context, manager, log),
            melo = MeloTtsBackend(context, manager, log),
            player = AudioPlayer(context, log),
        )
    }

    private suspend fun synthesizeAndPlay(
        rig: Rig,
        label: String,
        backend: TtsBackend,
        text: String,
    ) {
        rig.log.log("[MATRIX] $label start")
        backend.initialize()
        val audio = backend.synthesize(text)
        check(audio.samples.isNotEmpty()) { "$label returned empty PCM" }
        rig.player.play(audio, label)
        rig.log.log("[MATRIX] $label PASS")
    }

    @Test
    fun piperClean() = runBlocking {
        val rig = createRig()
        try {
            synthesizeAndPlay(rig, "Piper-clean", rig.piper, PIPER_TEXT)
        } finally {
            rig.release()
        }
    }

    @Test
    fun meloClean() = runBlocking {
        val rig = createRig()
        try {
            synthesizeAndPlay(rig, "Melo-clean", rig.melo, MELO_TEXT)
        } finally {
            rig.release()
        }
    }

    @Test
    fun piperThenMelo() = runBlocking {
        val rig = createRig()
        try {
            synthesizeAndPlay(rig, "Piper-PM", rig.piper, PIPER_TEXT)
            synthesizeAndPlay(rig, "Melo-PM", rig.melo, MELO_TEXT)
        } finally {
            rig.release()
        }
    }

    @Test
    fun meloThenPiper() = runBlocking {
        val rig = createRig()
        try {
            synthesizeAndPlay(rig, "Melo-MP", rig.melo, MELO_TEXT)
            synthesizeAndPlay(rig, "Piper-MP", rig.piper, PIPER_TEXT)
        } finally {
            rig.release()
        }
    }

    @Test
    fun repeatEachFiveTimes() = runBlocking {
        val rig = createRig()
        try {
            repeat(5) { index ->
                synthesizeAndPlay(
                    rig,
                    "Piper-repeat-${index + 1}",
                    rig.piper,
                    PIPER_TEXT,
                )
            }
            repeat(5) { index ->
                synthesizeAndPlay(
                    rig,
                    "Melo-repeat-${index + 1}",
                    rig.melo,
                    MELO_TEXT,
                )
            }
        } finally {
            rig.release()
        }
    }

    @Test
    fun stopDuringPlayback() = runBlocking {
        val rig = createRig()
        try {
            rig.piper.initialize()
            val audio = rig.piper.synthesize(PIPER_TEXT)
            check(audio.samples.isNotEmpty()) { "Piper returned empty PCM" }
            try {
                coroutineScope {
                    val playback = launch { rig.player.play(audio, "Piper-stop") }
                    delay(200)
                    rig.log.log("[MATRIX] issuing Stop during AudioTrack playback")
                    rig.player.stop()
                    playback.join()
                }
            } catch (e: Throwable) {
                rig.log.log("[MATRIX] Stop during playback handled gracefully: ${e.message}")
            }
            rig.log.log("[MATRIX] Stop-during-playback PASS")
        } finally {
            rig.release()
        }
    }

    @Test
    fun releaseThenReinitialize() = runBlocking {
        val first = createRig()
        synthesizeAndPlay(first, "Piper-before-release", first.piper, PIPER_TEXT)
        first.release()
        first.log.log("[MATRIX] first rig fully released")

        val second = createRig()
        try {
            synthesizeAndPlay(second, "Melo-after-release", second.melo, MELO_TEXT)
            synthesizeAndPlay(second, "Piper-after-release", second.piper, PIPER_TEXT)
            second.log.log("[MATRIX] release/reinitialize PASS")
        } finally {
            second.release()
        }
    }
}
