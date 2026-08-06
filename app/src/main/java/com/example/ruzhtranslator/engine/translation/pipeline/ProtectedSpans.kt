package com.example.ruzhtranslator.engine.translation.pipeline

import java.util.regex.Matcher
import java.util.regex.Pattern

data class MaskedResult(
    val maskedText: String,
    val protectedSpans: Map<String, String>
)

class ProtectedSpans {

    private val urlPattern = Pattern.compile("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+")
    private val emailPattern = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}")
    private val filePathPattern = Pattern.compile("(/[a-zA-Z0-9_.-]+)+|([A-Z]:\\\\[a-zA-Z0-9_.-]+)")
    private val placeholderPattern = Pattern.compile("\\{[0-9a-zA-Z_-]+\\}|%[0-9$]*[sdft]")

    fun mask(text: String): MaskedResult {
        if (text.isBlank()) return MaskedResult(text, emptyMap())

        val spansMap = mutableMapOf<String, String>()
        var counter = 0
        var currentText = text

        fun replaceMatches(pattern: Pattern, prefix: String) {
            val matcher = pattern.matcher(currentText)
            val sb = StringBuffer()
            while (matcher.find()) {
                val originalMatch = matcher.group()
                val placeholder = "___${prefix}_${counter++}___"
                spansMap[placeholder] = originalMatch
                matcher.appendReplacement(sb, Matcher.quoteReplacement(placeholder))
            }
            matcher.appendTail(sb)
            currentText = sb.toString()
        }

        replaceMatches(urlPattern, "URL")
        replaceMatches(emailPattern, "EMAIL")
        replaceMatches(placeholderPattern, "VAR")
        replaceMatches(filePathPattern, "PATH")

        return MaskedResult(currentText, spansMap)
    }

    fun unmask(translatedText: String, spansMap: Map<String, String>): String {
        if (spansMap.isEmpty() || translatedText.isBlank()) return translatedText

        var restoredText = translatedText
        for ((placeholder, original) in spansMap) {
            restoredText = restoredText.replace(placeholder, original)
        }
        return restoredText
    }
}
