package com.example.ruzhtranslator.engine.tts

import android.content.Context
import android.os.Environment
import com.example.ruzhtranslator.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

data class AudioStats(
    val minimum: Float,
    val maximum: Float,
    val rms: Double,
    val nanCount: Int,
    val infinityCount: Int,
    val zeroCount: Int,
    val durationSeconds: Double,
)

object AudioArtifacts {
    private const val SILENCE_RMS = 0.0001

    suspend fun validateAndSave(
        context: Context,
        label: String,
        filename: String,
        text: String,
        audio: GeneratedAudio,
        log: DiagnosticLog,
    ): File? = withContext(Dispatchers.IO) {
        val stats = analyze(audio)
        log.log("[$label] PCM samples: ${audio.samples.size}; sample rate: ${audio.sampleRate}")
        log.log(
            "[$label] min=${fmt(stats.minimum.toDouble())}; max=${fmt(stats.maximum.toDouble())}; " +
                "RMS=${fmt(stats.rms)}; NaN=${stats.nanCount}; Infinity=${stats.infinityCount}; " +
                "zeros=${stats.zeroCount}",
        )
        log.log("[$label] audio duration: ${fmt(stats.durationSeconds)} s")

        val fatalErrors = mutableListOf<String>()
        if (audio.samples.isEmpty()) fatalErrors += "PCM is empty"
        if (audio.sampleRate <= 0) fatalErrors += "sample rate is invalid"
        if (stats.nanCount > 0) fatalErrors += "PCM contains NaN"
        if (stats.infinityCount > 0) fatalErrors += "PCM contains Infinity"
        if (stats.zeroCount == audio.samples.size) fatalErrors += "PCM is entirely zero"

        check(fatalErrors.isEmpty()) { "Ошибка озвучивания: оффлайн-модель синтеза речи вернула пустой аудиопоток (${fatalErrors.joinToString()})" }

        val warnings = mutableListOf<String>()
        if (stats.rms <= SILENCE_RMS) warnings += "RMS ${stats.rms} is below $SILENCE_RMS"

        val codePointCount = text.codePointCount(0, text.length)
        val minDuration = 0.3
        val maxDuration = codePointCount * 0.45 + 10.0
        if (stats.durationSeconds !in minDuration..maxDuration) {
            warnings += "duration ${stats.durationSeconds}s is outside $minDuration..${maxDuration}s"
        }

        if (warnings.isNotEmpty()) {
            log.log("[$label] Audio validation note: ${warnings.joinToString()}")
        }

        if (BuildConfig.DEBUG) {
            val outputDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                "tts-debug",
            )
            check(outputDir.exists() || outputDir.mkdirs()) { "Cannot create ${outputDir.absolutePath}" }
            val output = File(outputDir, filename)
            writePcm16MonoWav(output, audio)
            verifyWav(output, audio.sampleRate, audio.samples.size)
            log.log("[$label] WAV verified: ${output.absolutePath}; bytes=${output.length()}")
            output
        } else {
            null
        }
    }

    fun analyze(audio: GeneratedAudio): AudioStats {
        if (audio.samples.isEmpty()) {
            return AudioStats(0f, 0f, 0.0, 0, 0, 0, 0.0)
        }
        var min = Float.POSITIVE_INFINITY
        var max = Float.NEGATIVE_INFINITY
        var sumSquares = 0.0
        var finiteCount = 0
        var nan = 0
        var infinity = 0
        var zeros = 0
        audio.samples.forEach { sample ->
            when {
                sample.isNaN() -> nan++
                sample.isInfinite() -> infinity++
                else -> {
                    if (sample < min) min = sample
                    if (sample > max) max = sample
                    if (abs(sample) <= 1e-9f) zeros++
                    sumSquares += sample.toDouble() * sample.toDouble()
                    finiteCount++
                }
            }
        }
        val rms = if (finiteCount == 0) 0.0 else sqrt(sumSquares / finiteCount)
        return AudioStats(
            minimum = if (finiteCount == 0) 0f else min,
            maximum = if (finiteCount == 0) 0f else max,
            rms = rms,
            nanCount = nan,
            infinityCount = infinity,
            zeroCount = zeros,
            durationSeconds = if (audio.sampleRate > 0) {
                audio.samples.size.toDouble() / audio.sampleRate
            } else {
                0.0
            },
        )
    }

    private fun writePcm16MonoWav(file: File, audio: GeneratedAudio) {
        val dataBytes = audio.samples.size * 2
        DataOutputStream(BufferedOutputStream(FileOutputStream(file))).use { out ->
            out.writeBytes("RIFF")
            writeIntLe(out, 36 + dataBytes)
            out.writeBytes("WAVE")
            out.writeBytes("fmt ")
            writeIntLe(out, 16)
            writeShortLe(out, 1)
            writeShortLe(out, 1)
            writeIntLe(out, audio.sampleRate)
            writeIntLe(out, audio.sampleRate * 2)
            writeShortLe(out, 2)
            writeShortLe(out, 16)
            out.writeBytes("data")
            writeIntLe(out, dataBytes)
            audio.samples.forEach { sample ->
                val value = (sample.coerceIn(-1f, 1f) * 32767f).toInt()
                writeShortLe(out, value)
            }
        }
    }

    private fun verifyWav(file: File, sampleRate: Int, sampleCount: Int) {
        RandomAccessFile(file, "r").use { wav ->
            val header = ByteArray(44)
            check(wav.read(header) == 44) { "Short WAV header" }
            check(String(header, 0, 4, Charsets.US_ASCII) == "RIFF") { "Missing RIFF" }
            check(String(header, 8, 4, Charsets.US_ASCII) == "WAVE") { "Missing WAVE" }
            check(String(header, 12, 4, Charsets.US_ASCII) == "fmt ") { "Missing fmt" }
            check(leShort(header, 20) == 1) { "WAV is not PCM" }
            check(leShort(header, 22) == 1) { "WAV is not mono" }
            check(leInt(header, 24) == sampleRate) { "WAV sample rate mismatch" }
            check(leShort(header, 34) == 16) { "WAV is not PCM16" }
            check(String(header, 36, 4, Charsets.US_ASCII) == "data") { "Missing data" }
            check(leInt(header, 40) == sampleCount * 2) { "WAV data length mismatch" }
            check(file.length() == 44L + sampleCount * 2L) { "WAV file length mismatch" }
        }
    }

    private fun writeIntLe(out: DataOutputStream, value: Int) {
        out.writeByte(value and 0xff)
        out.writeByte(value ushr 8 and 0xff)
        out.writeByte(value ushr 16 and 0xff)
        out.writeByte(value ushr 24 and 0xff)
    }

    private fun writeShortLe(out: DataOutputStream, value: Int) {
        out.writeByte(value and 0xff)
        out.writeByte(value ushr 8 and 0xff)
    }

    private fun leShort(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

    private fun leInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)

    private fun fmt(value: Double): String = String.format(Locale.US, "%.6f", value)
}
