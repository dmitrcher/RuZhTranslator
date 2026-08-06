package com.example.ruzhtranslator.engine.translation.onnx

enum class DecodingProfile(
    val numBeams: Int,
    val maxNewTokens: Int,
    val earlyStopping: Boolean
) {
    FAST_GREEDY(numBeams = 1, maxNewTokens = 128, earlyStopping = true),
    BALANCED_BEAM_2(numBeams = 2, maxNewTokens = 256, earlyStopping = true),
    QUALITY_BEAM_4(numBeams = 4, maxNewTokens = 512, earlyStopping = false)
}

object LengthBucket {
    private val BUCKETS = intArrayOf(32, 64, 128, 256, 512)

    fun selectBucket(length: Int): Int {
        for (bucket in BUCKETS) {
            if (length <= bucket) return bucket
        }
        return BUCKETS.last()
    }
}
