package com.example.ruzhtranslator.core.resource

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

enum class ResourceClass(val maxConcurrent: Int, val weightMb: Int) {
    LARGE_NMT(maxConcurrent = 1, weightMb = 500),
    LARGE_TTS(maxConcurrent = 1, weightMb = 200),
    ASR(maxConcurrent = 1, weightMb = 150),
    OCR(maxConcurrent = 2, weightMb = 100),
    SCREEN_CAPTURE(maxConcurrent = 1, weightMb = 50)
}

data class ResourceLease(
    val id: String = UUID.randomUUID().toString(),
    val resourceClass: ResourceClass,
    val priority: Int,
    val onRelease: () -> Unit
) : AutoCloseable {
    override fun close() {
        onRelease()
    }
}

interface ResourceBudgetManager {
    suspend fun acquire(resourceClass: ResourceClass, priority: Int = 0): ResourceLease
    suspend fun release(lease: ResourceLease)
    fun onTrimMemory(level: Int)
    fun getActiveCount(resourceClass: ResourceClass): Int
}

class DefaultResourceBudgetManager(
    private val maxTotalMemoryMb: Int = 1024
) : ResourceBudgetManager {

    private val mutex = Mutex()
    private val activeLeases = mutableMapOf<String, ResourceLease>()

    override suspend fun acquire(resourceClass: ResourceClass, priority: Int): ResourceLease = mutex.withLock {
        val currentClassCount = activeLeases.values.count { it.resourceClass == resourceClass }
        if (currentClassCount >= resourceClass.maxConcurrent) {
            // Find lowest priority lease of same class to evict if lower priority than requested
            val evictionCandidate = activeLeases.values
                .filter { it.resourceClass == resourceClass && it.priority < priority }
                .minByOrNull { it.priority }

            if (evictionCandidate != null) {
                evictionCandidate.close()
                activeLeases.remove(evictionCandidate.id)
            }
        }

        lateinit var lease: ResourceLease
        lease = ResourceLease(
            resourceClass = resourceClass,
            priority = priority,
            onRelease = {
                // Synchronous release callback
                activeLeases.remove(lease.id)
            }
        )
        activeLeases[lease.id] = lease
        lease
    }

    override suspend fun release(lease: ResourceLease) = mutex.withLock {
        lease.close()
        activeLeases.remove(lease.id)
        Unit
    }

    override fun onTrimMemory(level: Int) {
        // Under critical memory pressure, evict non-essential leases
        if (level >= 60 /* TRIM_MEMORY_MODERATE or higher */) {
            val toEvict = activeLeases.values.filter { it.priority == 0 }
            for (lease in toEvict) {
                try { lease.close() } catch (_: Exception) {}
                activeLeases.remove(lease.id)
            }
        }
    }

    override fun getActiveCount(resourceClass: ResourceClass): Int {
        return activeLeases.values.count { it.resourceClass == resourceClass }
    }
}
