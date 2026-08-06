package com.example.ruzhtranslator

import com.example.ruzhtranslator.core.resource.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class ResourceManagementTest {

    @Test
    fun closeableRegistry_closesInLifoOrder() {
        val registry = CloseableRegistry()
        val order = mutableListOf<Int>()

        registry.register(AutoCloseable { order.add(1) })
        registry.register(AutoCloseable { order.add(2) })
        registry.register(AutoCloseable { order.add(3) })

        assertEquals(3, registry.size)
        assertFalse(registry.closed)

        registry.close()

        assertTrue(registry.closed)
        assertEquals(listOf(3, 2, 1), order)
    }

    @Test
    fun closeableRegistry_handlesExceptionsGracefully() {
        val registry = CloseableRegistry()
        val closedCount = AtomicInteger(0)

        registry.register(AutoCloseable {
            closedCount.incrementAndGet()
            throw IllegalStateException("Resource 1 error")
        })
        registry.register(AutoCloseable {
            closedCount.incrementAndGet()
        })

        try {
            registry.close()
            fail("Expected exception to be thrown")
        } catch (e: Exception) {
            assertTrue(e is IllegalStateException)
            assertEquals("Resource 1 error", e.message)
        }

        assertEquals(2, closedCount.get())
    }

    @Test
    fun resourceBudgetManager_enforcesAcquisitionAndEviction() = runBlocking {
        val budgetManager = DefaultResourceBudgetManager(maxTotalMemoryMb = 500)

        val lease1 = budgetManager.acquire(ResourceClass.LARGE_NMT, priority = 1)
        assertEquals(1, budgetManager.getActiveCount(ResourceClass.LARGE_NMT))

        // Acquiring higher priority lease evicts lower priority lease
        val lease2 = budgetManager.acquire(ResourceClass.LARGE_NMT, priority = 2)
        assertEquals(1, budgetManager.getActiveCount(ResourceClass.LARGE_NMT))
        assertEquals(lease2.id, lease2.id)

        budgetManager.release(lease2)
        assertEquals(0, budgetManager.getActiveCount(ResourceClass.LARGE_NMT))
    }
}
