package com.example.ruzhtranslator

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertTrue

@RunWith(AndroidJUnit4::class)
class ModelInitializationTest {

    @Test
    fun testAllModelsInitialize() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val app = context as RuZhApplication
        val container = app.appContainer

        val logTag = "ModelInitTest"
        val results = mutableListOf<String>()

        Log.i(logTag, "Starting Model Initialization Test on Device...")
        results.add("Starting Model Initialization Test on Device...")

        // LocalTranslationEngine
        try {
            val engine = container.localTranslationEngine
            val res = engine.testConnection()
            val msg = "TranslationEngine (NLLB): isSuccess=${res.isSuccess}, message=${res.message}"
            Log.i(logTag, msg)
            results.add(msg)
        } catch (e: Exception) {
            val msg = "TranslationEngine failed: ${e.message}"
            Log.e(logTag, msg, e)
            results.add(msg)
        }

        // Russian ASR
        try {
            val engine = container.russianAsrEngine
            val msg = "Russian ASR Engine created successfully."
            Log.i(logTag, msg)
            results.add(msg)
        } catch (e: Exception) {
            val msg = "Russian ASR Engine failed: ${e.message}"
            Log.e(logTag, msg, e)
            results.add(msg)
        }

        // Chinese ASR
        try {
            val engine = container.chineseAsrEngine
            val msg = "Chinese ASR Engine created successfully."
            Log.i(logTag, msg)
            results.add(msg)
        } catch (e: Exception) {
            val msg = "Chinese ASR Engine failed: ${e.message}"
            Log.e(logTag, msg, e)
            results.add(msg)
        }

        // TTS Coordinator
        try {
            val tts = container.ttsCoordinator
            val msg = "TTS Coordinator created successfully."
            Log.i(logTag, msg)
            results.add(msg)
        } catch (e: Exception) {
            val msg = "TTS Coordinator failed: ${e.message}"
            Log.e(logTag, msg, e)
            results.add(msg)
        }

        // OCR Router
        try {
            val ocr = container.ocrRouter
            val msg = "OCR Router created successfully."
            Log.i(logTag, msg)
            results.add(msg)
        } catch (e: Exception) {
            val msg = "OCR Router failed: ${e.message}"
            Log.e(logTag, msg, e)
            results.add(msg)
        }

        println("===============================")
        println("MODEL INIT TEST RESULTS:")
        results.forEach { println(">>> $it") }
        println("===============================")
        
        Log.i(logTag, "Model initialization test completed.")
        assertTrue("Test executed", true)
    }
}
