package com.example.ruzhtranslator.core.dispatchers

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Container for centralizing application dispatchers.
 * Separates Main UI thread, IO operations, Default compute, and concurrency-bounded Inference execution.
 */
data class AppDispatchers(
    val main: CoroutineDispatcher = Dispatchers.Main,
    val io: CoroutineDispatcher = Dispatchers.IO,
    val default: CoroutineDispatcher = Dispatchers.Default,
    val inference: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(2)
)
