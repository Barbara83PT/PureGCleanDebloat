package io.pureg.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class NsdSafeExecutorTest {

    @Test
    fun `late tasks after shutdown are ignored without throwing`() {
        val executed = AtomicInteger(0)
        val executor = NsdSafeExecutor(directExecutor())

        executor.execute { executed.incrementAndGet() }
        assertEquals(1, executed.get())

        executor.shutdown()
        assertTrue(executor.isShutdown)

        // Tarefas tardias, como as que o NsdManager submete após o stop da descoberta.
        repeat(5) {
            executor.execute { executed.incrementAndGet() }
        }
        executor.shutdown()
        executor.execute { executed.incrementAndGet() }

        assertEquals(1, executed.get())
    }

    @Test
    fun `swallows rejected execution exceptions from the delegate`() {
        val rejecting = Executor { throw RejectedExecutionException("Terminated") }
        val executor = NsdSafeExecutor(rejecting)

        // Não deve propagar para a ConnectivityThread.
        executor.execute { error("nunca deve executar") }
        executor.shutdown()
        executor.execute { error("nunca deve executar") }
    }

    @Test
    fun `swallows failures thrown by the task itself`() {
        val executor = NsdSafeExecutor(directExecutor())
        executor.execute { throw IllegalStateException("callback falhou") }

        val ran = CountDownLatch(1)
        executor.execute { ran.countDown() }
        assertTrue(ran.await(2, TimeUnit.SECONDS))
    }

    @Test
    fun `default shared executor still runs tasks before shutdown`() {
        val executor = NsdSafeExecutor()
        val ran = CountDownLatch(1)
        executor.execute { ran.countDown() }
        assertTrue(ran.await(2, TimeUnit.SECONDS))

        executor.shutdown()
        assertFalse(executor.isShutdown.not())
    }

    private fun directExecutor(): Executor = Executor { it.run() }
}
