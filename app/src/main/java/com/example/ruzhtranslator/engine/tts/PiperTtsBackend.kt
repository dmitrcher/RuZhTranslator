package com.example.ruzhtranslator.engine.tts

import android.content.Context
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class PiperTtsBackend(
    private val context: Context,
    private val modelManager: ModelManager,
    private val log: DiagnosticLog,
) : TtsBackend {
    private val initMutex = Mutex()
    private val cancelled = AtomicBoolean(false)
    @Volatile private var engine: OfflineTts? = null

    override suspend fun initialize() {
        if (engine != null) return
        initMutex.withLock {
            if (engine != null) return
            withContext(Dispatchers.IO) {
                try {
                    val prepared = modelManager.prepare(ModelSpecs.piper)
                    ModelSpecs.piper.logSignature(log)
                    val config = OfflineTtsConfig(
                        model = OfflineTtsModelConfig(
                            vits = OfflineTtsVitsModelConfig(
                                model = prepared.model.absolutePath,
                                tokens = prepared.root.resolve("tokens.txt").absolutePath,
                                dataDir = prepared.root.resolve("espeak-ng-data").absolutePath,
                                noiseScale = 0.667f,
                                noiseScaleW = 0.8f,
                                lengthScale = 1.0f,
                            ),
                            numThreads = 2,
                            debug = true,
                            provider = "cpu",
                        ),
                        maxNumSentences = 1,
                        silenceScale = 0.2f,
                    )
                    log.log("[Piper] loading ONNX Runtime session; provider=cpu; threads=2")
                    val loaded = OfflineTts(assetManager = null, config = config)
                    check(loaded.sampleRate() == ModelSpecs.piper.sampleRate) {
                        "Piper sample rate mismatch: ${loaded.sampleRate()}"
                    }
                    check(loaded.numSpeakers() == 1) {
                        "Piper speaker count mismatch: ${loaded.numSpeakers()}"
                    }
                    engine = loaded
                    log.log("[Piper] model load successful; sampleRate=${loaded.sampleRate()}; speakers=${loaded.numSpeakers()}")
                } catch (error: Throwable) {
                    log.exception("[Piper] initialization failed", error)
                    throw error
                }
            }
        }
    }

    override suspend fun synthesize(text: String): GeneratedAudio = withContext(Dispatchers.Default) {
        initialize()
        cancelled.set(false)
        val trace = TextTraces.piper(text)
        TextTraces.log("Piper", text, trace, log)
        val started = SystemClock.elapsedRealtimeNanos()
        try {
            val native = checkNotNull(engine) { "Piper engine is not initialized" }
                .generateWithConfigAndCallback(
                    text = text,
                    config = GenerationConfig(sid = 0, speed = 1.0f, silenceScale = 0.2f),
                    callback = this@PiperTtsBackend::generationCallback,
                )
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
            log.log("[Piper] native preprocess + CPU inference time: $elapsedMs ms")
            if (cancelled.get()) throw CancellationException("Piper generation cancelled")
            val audio = GeneratedAudio(native.samples, native.sampleRate)
            AudioArtifacts.validateAndSave(
                context,
                "Piper",
                "piper_debug.wav",
                text,
                audio,
                log,
            )
            audio
        } catch (error: Throwable) {
            if (error !is CancellationException) log.exception("[Piper] synthesis failed", error)
            throw error
        }
    }

    override fun cancel() {
        cancelled.set(true)
        log.log("[Piper] cancellation flag set")
    }

    // JNI looks up invoke([F)Ljava/lang/Integer; on the callback class. A bound method
    // reference preserves that concrete FloatArray signature with Kotlin 2.x.
    private fun generationCallback(@Suppress("UNUSED_PARAMETER") samples: FloatArray): Int =
        if (cancelled.get()) 0 else 1

    override fun release() {
        val value = engine ?: return
        engine = null
        try {
            value.release()
            log.log("[Piper] OrtSession/native frontend released")
        } catch (error: Throwable) {
            log.exception("[Piper] release failed", error)
            throw error
        }
    }
}
