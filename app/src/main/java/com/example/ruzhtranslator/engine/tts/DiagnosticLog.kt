package com.example.ruzhtranslator.engine.tts

import android.content.Context
import android.util.Log
import com.example.ruzhtranslator.core.util.AppLogger
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

class DiagnosticLog(context: Context) {
    private val observers = CopyOnWriteArrayList<(String) -> Unit>()
    private val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val lock = Any()

    val file: File = File(
        context.getExternalFilesDir(null) ?: context.filesDir,
        "tts-debug/full_run.log",
    )

    init {
        file.parentFile?.mkdirs()
        log("============================================================")
        log("Application session started")
        log("Full persistent log: ${file.absolutePath}")
    }

    fun observe(observer: (String) -> Unit) {
        observers += observer
    }

    fun log(message: String) {
        val line = "${timestamp.format(Date())} $message"
        synchronized(lock) {
            file.appendText(line + "\n")
        }
        Log.i(TAG, message)
        AppLogger.i(TAG, message)
        observers.forEach { it(line) }
    }

    fun exception(context: String, error: Throwable) {
        val writer = StringWriter()
        error.printStackTrace(PrintWriter(writer))
        val message = "$context\n$writer"
        synchronized(lock) {
            file.appendText("${timestamp.format(Date())} $message\n")
        }
        Log.e(TAG, context, error)
        AppLogger.e(TAG, context, error)
        observers.forEach { it("${timestamp.format(Date())} $message") }
    }

    companion object {
        const val TAG = "LocalOnnxTts"
    }
}
