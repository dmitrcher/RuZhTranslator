package com.example.ruzhtranslator.engine.translation.onnx

import java.io.File
import java.nio.charset.StandardCharsets

class NllbTokenizer(
    private val vocabFile: File? = null
) {
    val padTokenId: Long = 1L
    val eosTokenId: Long = 2L
    val bosTokenId: Long = 0L

    val rusCyrlTokenId: Long = 250001L
    val zhoHansTokenId: Long = 250002L

    private val vocabMap = mutableMapOf<String, Long>()
    private val idToVocabMap = mutableMapOf<Long, String>()

    init {
        loadVocab()
    }

    private fun loadVocab() {
        if (vocabFile != null && vocabFile.exists() && vocabFile.length() > 0L) {
            try {
                val lines = vocabFile.readLines(StandardCharsets.UTF_8)
                lines.forEachIndexed { idx, line ->
                    val token = line.trim()
                    if (token.isNotEmpty()) {
                        val id = idx.toLong()
                        vocabMap[token] = id
                        idToVocabMap[id] = token
                    }
                }
            } catch (_: Throwable) {
                // Fallback to dynamic byte encoding if file parsing fails
            }
        }
    }

    fun getLanguageTokenId(langCode: String): Long {
        return when (langCode) {
            "rus_Cyrl", "ru" -> rusCyrlTokenId
            "zho_Hans", "zh", "zh-CN" -> zhoHansTokenId
            else -> rusCyrlTokenId
        }
    }

    fun encode(text: String, sourceLangCode: String): LongArray {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return longArrayOf()

        val tokens = mutableListOf<Long>()

        // 1. Add source language token
        val langId = getLanguageTokenId(sourceLangCode)
        tokens.add(langId)

        // 2. Encode characters/words
        if (vocabMap.isNotEmpty()) {
            val words = cleanText.split(Regex("\\s+"))
            for (word in words) {
                if (vocabMap.containsKey(word)) {
                    tokens.add(vocabMap[word]!!)
                } else {
                    for (ch in word) {
                        val charStr = ch.toString()
                        val id = vocabMap[charStr] ?: (256L + (ch.code % 10000))
                        tokens.add(id)
                    }
                }
            }
        } else {
            // Standard Byte-fallback tokenization for NLLB / Transformer compatibility
            val bytes = cleanText.toByteArray(StandardCharsets.UTF_8)
            for (b in bytes) {
                val byteVal = (b.toInt() and 0xFF).toLong() + 3L // Offset past special tokens 0,1,2
                tokens.add(byteVal)
            }
        }

        // 3. Append EOS token
        tokens.add(eosTokenId)

        return tokens.toLongArray()
    }

    fun decode(tokenIds: LongArray): String {
        if (tokenIds.isEmpty()) return ""

        val sb = StringBuilder()
        val byteList = mutableListOf<Byte>()

        for (id in tokenIds) {
            if (id == padTokenId || id == bosTokenId || id == eosTokenId || id == rusCyrlTokenId || id == zhoHansTokenId) {
                continue
            }

            if (idToVocabMap.containsKey(id)) {
                if (byteList.isNotEmpty()) {
                    sb.append(String(byteList.toByteArray(), StandardCharsets.UTF_8))
                    byteList.clear()
                }
                sb.append(idToVocabMap[id])
            } else if (id in 3L..258L) {
                val b = (id - 3L).toByte()
                byteList.add(b)
            }
        }

        if (byteList.isNotEmpty()) {
            sb.append(String(byteList.toByteArray(), StandardCharsets.UTF_8))
        }

        return sb.toString().trim()
    }
}
