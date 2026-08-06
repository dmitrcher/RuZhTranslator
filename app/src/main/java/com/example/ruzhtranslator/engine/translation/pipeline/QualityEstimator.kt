package com.example.ruzhtranslator.engine.translation.pipeline

enum class QualityViolation {
    EMPTY_OUTPUT,
    NUMBER_MISMATCH,
    PROTECTED_SPAN_CORRUPTED,
    EXCESSIVE_LENGTH_RATIO,
    REPETITIVE_NGRAMS
}

data class QualityAssessment(
    val score: Float, // 0.0 to 1.0
    val violations: Set<QualityViolation>,
    val cloudFallbackRecommended: Boolean
)

class QualityEstimator {

    fun assess(
        sourceText: String,
        translatedText: String,
        maskedSpans: Map<String, String> = emptyMap()
    ): QualityAssessment {
        val violations = mutableSetOf<QualityViolation>()
        var penalty = 0.0f

        if (translatedText.isBlank()) {
            violations.add(QualityViolation.EMPTY_OUTPUT)
            return QualityAssessment(0.0f, violations, cloudFallbackRecommended = true)
        }

        // 1. Number preservation check
        val sourceNumbers = extractNumbers(sourceText)
        val translatedNumbers = extractNumbers(translatedText)
        if (sourceNumbers != translatedNumbers) {
            violations.add(QualityViolation.NUMBER_MISMATCH)
            penalty += 0.3f
        }

        // 2. Protected span preservation check
        for (placeholder in maskedSpans.keys) {
            if (translatedText.contains(placeholder)) {
                // Unrestored placeholder remaining in output
                violations.add(QualityViolation.PROTECTED_SPAN_CORRUPTED)
                penalty += 0.4f
                break
            }
        }

        // 3. Length ratio anomaly check
        val ratio = translatedText.length.toFloat() / sourceText.length.coerceAtLeast(1).toFloat()
        if (ratio > 4.5f || (sourceText.length > 20 && ratio < 0.15f)) {
            violations.add(QualityViolation.EXCESSIVE_LENGTH_RATIO)
            penalty += 0.3f
        }

        val score = (1.0f - penalty).coerceIn(0.0f, 1.0f)
        val fallback = score < 0.6f || violations.contains(QualityViolation.EMPTY_OUTPUT)

        return QualityAssessment(score, violations, cloudFallbackRecommended = fallback)
    }

    private fun extractNumbers(text: String): List<String> {
        val regex = Regex("[0-9]+(\\.[0-9]+)?")
        return regex.findAll(text).map { it.value }.toList()
    }
}
