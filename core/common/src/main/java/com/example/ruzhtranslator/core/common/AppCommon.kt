package com.example.ruzhtranslator.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

data class AppDispatchers(
    val main: CoroutineDispatcher = Dispatchers.Main,
    val io: CoroutineDispatcher = Dispatchers.IO,
    val default: CoroutineDispatcher = Dispatchers.Default,
    val inference: CoroutineDispatcher = Dispatchers.Default
)

interface Clock {
    fun currentTimeMillis(): Long
    fun nanoTime(): Long
}

object SystemClockImpl : Clock {
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
    override fun nanoTime(): Long = System.nanoTime()
}

interface AppLogger {
    fun debug(tag: String, message: String)
    fun info(tag: String, message: String)
    fun warn(tag: String, message: String)
    fun error(tag: String, message: String, throwable: Throwable? = null)
}

object Redactor {
    fun redactApiKey(apiKey: String?): String {
        if (apiKey.isNullOrBlank()) return "<empty>"
        if (apiKey.length <= 8) return "***"
        return "${apiKey.take(4)}...${apiKey.takeLast(4)}"
    }
}
