package com.example.ruzhtranslator.core.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {

    private const val TAG = "RuZhTranslatorDebug"
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private var logFile: File? = null

    private val _logsFlow = MutableStateFlow<List<String>>(emptyList())
    val logsFlow: StateFlow<List<String>> = _logsFlow.asStateFlow()

    fun init(context: Context) {
        val logsDir = File(context.filesDir, "logs")
        if (!logsDir.exists()) logsDir.mkdirs()
        logFile = File(logsDir, "app_debug.log")
        i(TAG, "==== AppLogger Initialized ====")
    }

    fun d(tag: String, message: String) {
        val formatted = formatLog("DEBUG", tag, message)
        try { Log.d(tag, message) } catch (_: Throwable) { println(formatted) }
        appendToFileAndState(formatted)
    }

    fun i(tag: String, message: String) {
        val formatted = formatLog("INFO", tag, message)
        try { Log.i(tag, message) } catch (_: Throwable) { println(formatted) }
        appendToFileAndState(formatted)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        val msgWithCause = if (throwable != null) "$message | Cause: ${throwable.message}" else message
        val formatted = formatLog("WARN", tag, msgWithCause)
        try { Log.w(tag, msgWithCause, throwable) } catch (_: Throwable) { println(formatted) }
        appendToFileAndState(formatted)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val msgWithCause = if (throwable != null) "$message | Exception: ${throwable.stackTraceToString()}" else message
        val formatted = formatLog("ERROR", tag, msgWithCause)
        try { Log.e(TAG, "[$tag] $msgWithCause", throwable) } catch (_: Throwable) { println(formatted) }
        appendToFileAndState(formatted)
    }

    private fun formatLog(level: String, tag: String, message: String): String {
        val time = dateFormat.format(Date())
        return "[$time] [$level] [$tag] $message"
    }

    @Synchronized
    private fun appendToFileAndState(logLine: String) {
        val currentList = _logsFlow.value.toMutableList()
        if (currentList.size > 200) currentList.removeAt(0)
        currentList.add(logLine)
        _logsFlow.value = currentList

        try {
            logFile?.let { file ->
                FileOutputStream(file, true).use { out ->
                    out.write((logLine + "\n").toByteArray(Charsets.UTF_8))
                }
            }
        } catch (_: Exception) {}
    }

    fun getLogs(): List<String> = _logsFlow.value

    fun clearLogs() {
        _logsFlow.value = emptyList()
        try {
            logFile?.delete()
        } catch (_: Exception) {}
    }
}
