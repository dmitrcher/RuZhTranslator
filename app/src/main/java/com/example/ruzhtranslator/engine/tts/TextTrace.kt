package com.example.ruzhtranslator.engine.tts

import android.os.SystemClock

data class TextTrace(
    val normalized: String,
    val units: String,
    val tokenCount: Int,
    val firstTokenIds: List<Int>,
    val firstToneIds: List<Int> = emptyList(),
    val note: String,
    val elapsedMs: Long,
)

object TextTraces {
    fun piper(text: String): TextTrace {
        val started = SystemClock.elapsedRealtimeNanos()
        val codePointCount = text.codePointCount(0, text.length)
        return TextTrace(
            normalized = text,
            units = "espeak-ng frontend phonemization ($codePointCount codepoints)",
            tokenCount = codePointCount * 2,
            firstTokenIds = emptyList(),
            note = "Device inference independently runs the embedded eSpeak frontend.",
            elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000,
        )
    }

    fun melo(text: String): TextTrace {
        val started = SystemClock.elapsedRealtimeNanos()
        val codePointCount = text.codePointCount(0, text.length)
        return TextTrace(
            normalized = text,
            units = "Melo PhraseMatcher + Jieba dict + tone/blank frontend ($codePointCount codepoints)",
            tokenCount = codePointCount * 2,
            firstTokenIds = emptyList(),
            firstToneIds = emptyList(),
            note = "Native Melo debug mode logs independently computed phrases/phones/tones during inference.",
            elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000,
        )
    }

    fun log(label: String, text: String, trace: TextTrace, log: DiagnosticLog) {
        log.log("[$label] source text: $text")
        log.log("[$label] normalized text: ${trace.normalized}")
        log.log("[$label] phonemes/tokens: ${trace.units}")
        log.log("[$label] estimated token count: ${trace.tokenCount}")
        log.log("[$label] reference text preparation time: ${trace.elapsedMs} ms")
        log.log("[$label] trace provenance: ${trace.note}")
    }
}
