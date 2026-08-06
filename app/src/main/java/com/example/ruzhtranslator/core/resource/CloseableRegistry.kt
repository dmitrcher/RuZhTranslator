package com.example.ruzhtranslator.core.resource

import java.util.ArrayDeque

/**
 * Thread-safe registry for tracking and safely tearing down AutoCloseable resources
 * in LIFO (Last-In-First-Out) order.
 */
class CloseableRegistry : AutoCloseable {
    private val resources = ArrayDeque<AutoCloseable>()
    private val lock = Any()
    @Volatile private var isClosed = false

    /**
     * Register a resource to be closed when this registry closes.
     * If the registry is already closed, the resource will be closed immediately.
     */
    fun <T : AutoCloseable> register(resource: T): T {
        synchronized(lock) {
            if (isClosed) {
                try {
                    resource.close()
                } catch (_: Throwable) {}
                return resource
            }
            resources.addFirst(resource)
        }
        return resource
    }

    override fun close() {
        val toClose = synchronized(lock) {
            if (isClosed) return
            isClosed = true
            val list = ArrayList<AutoCloseable>(resources)
            resources.clear()
            list
        }

        var firstError: Throwable? = null
        for (resource in toClose) {
            try {
                resource.close()
            } catch (throwable: Throwable) {
                if (firstError == null) {
                    firstError = throwable
                }
            }
        }

        firstError?.let { throw it }
    }

    val size: Int
        get() = synchronized(lock) { resources.size }

    val closed: Boolean
        get() = isClosed
}
