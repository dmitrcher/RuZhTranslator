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

class MeloTtsBackend(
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
                    val prepared = modelManager.prepare(ModelSpecs.melo)
                    ModelSpecs.melo.logSignature(log)
                    val config = OfflineTtsConfig(
                        model = OfflineTtsModelConfig(
                            vits = OfflineTtsVitsModelConfig(
                                model = prepared.model.absolutePath,
                                lexicon = prepared.root.resolve("lexicon.txt").absolutePath,
                                tokens = prepared.root.resolve("tokens.txt").absolutePath,
                                dataDir = "",
                                dictDir = prepared.root.resolve("dict").absolutePath,
                                noiseScale = 0.667f,
                                noiseScaleW = 0.8f,
                                lengthScale = 1.0f,
                            ),
                            numThreads = 2,
                            debug = true,
                            provider = "cpu",
                        ),
                        ruleFsts = listOf("date.fst", "number.fst")
                            .joinToString(",") { prepared.root.resolve(it).absolutePath },
                        maxNumSentences = 1,
                        silenceScale = 0.2f,
                    )
                    log.log("[Melo] resources: tokens.txt + lexicon.txt + date/number FST; dict/ retained")
                    log.log("[Melo] phone.fst and new_heteronym.fst retained as model-package resources")
                    log.log("[Melo] loading ONNX Runtime session; provider=cpu; threads=2")
                    val loaded = OfflineTts(assetManager = null, config = config)
                    check(loaded.sampleRate() == ModelSpecs.melo.sampleRate) {
                        "Melo sample rate mismatch: ${loaded.sampleRate()}"
                    }
                    check(loaded.numSpeakers() == 1) {
                        "Melo speaker count mismatch: ${loaded.numSpeakers()}"
                    }
                    engine = loaded
                    log.log("[Melo] model load successful; sampleRate=${loaded.sampleRate()}; speakers=${loaded.numSpeakers()}")
                } catch (error: Throwable) {
                    log.exception("[Melo] initialization failed", error)
                    throw error
                }
            }
        }
    }

    override suspend fun synthesize(text: String): GeneratedAudio = withContext(Dispatchers.Default) {
        initialize()
        cancelled.set(false)
        val trace = TextTraces.melo(text)
        TextTraces.log("Melo", text, trace, log)
        log.log("[Melo] effective graph sid=1; language metadata ID=3")
        val started = SystemClock.elapsedRealtimeNanos()
        try {
            val native = checkNotNull(engine) { "Melo engine is not initialized" }
                .generateWithConfigAndCallback(
                    text = text,
                    config = GenerationConfig(sid = 0, speed = 1.0f, silenceScale = 0.2f),
                    callback = this@MeloTtsBackend::generationCallback,
                )
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
            log.log("[Melo] native normalization + frontend + CPU inference time: $elapsedMs ms")
            if (cancelled.get()) throw CancellationException("Melo generation cancelled")
            val audio = GeneratedAudio(native.samples, native.sampleRate)
            AudioArtifacts.validateAndSave(
                context,
                "Melo",
                "melo_debug.wav",
                text,
                audio,
                log,
            )
            audio
        } catch (error: Throwable) {
            if (error !is CancellationException) log.exception("[Melo] synthesis failed", error)
            throw error
        }
    }

    override fun cancel() {
        cancelled.set(true)
        log.log("[Melo] cancellation flag set")
    }

    // Keep a concrete FloatArray JVM signature for sherpa-onnx's native callback lookup.
    private fun generationCallback(@Suppress("UNUSED_PARAMETER") samples: FloatArray): Int =
        if (cancelled.get()) 0 else 1

    override fun release() {
        val value = engine ?: return
        engine = null
        try {
            value.release()
            log.log("[Melo] OrtSession/native frontend released")
        } catch (error: Throwable) {
            log.exception("[Melo] release failed", error)
            throw error
        }
    }
}
