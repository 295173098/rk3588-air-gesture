package com.rk3588.gesturelib

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class FrameSessionTest {
    @Test fun failedStartAndRepeatedStart() {
        val session = FrameSession()
        assertNull(session.acquire())
        assertFalse(session.start { false })
        assertFalse(session.active)
        var initializations = 0
        assertTrue(session.start { initializations++; true })
        assertTrue(session.start { initializations++; true })
        assertEquals(1, initializations)
    }

    @Test fun queuedFrameCannotCrossStopAndRestart() {
        val session = FrameSession()
        session.start { true }
        val old = session.acquire()!!
        assertNull(session.acquire())
        session.stop {}
        session.start { true }
        var processed = false
        session.run(old) { processed = true }
        assertFalse(processed)
        // Do not reuse capture buffers until the old task has actually finished.
        assertNull(session.acquire())
        session.finish(old)
        val current = session.acquire()!!
        session.finish(old)
        assertNull(session.acquire())
        session.run(current) { processed = true }
        assertTrue(processed)
        session.finish(current)
        assertNotNull(session.acquire())
    }

    @Test fun busyProducerReturnsWhileInferenceHoldsTheLifecycleLock() {
        val session = FrameSession()
        session.start { true }
        val lease = session.acquire()!!
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val workers = Executors.newFixedThreadPool(2)
        try {
            val inference = workers.submit {
                session.run(lease) { entered.countDown(); assertTrue(release.await(3, TimeUnit.SECONDS)) }
            }
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            // This times out if a busy frame tries to wait for inference instead of dropping.
            val nextFrame = workers.submit<FrameSession.Lease?> { session.acquire() }
            assertNull(nextFrame.get(1, TimeUnit.SECONDS))
            release.countDown()
            inference.get(3, TimeUnit.SECONDS)
        } finally {
            release.countDown()
            workers.shutdownNow()
        }
    }

    @Test fun stopWaitsForInferenceBeforeReleasingNativeResources() {
        val session = FrameSession()
        session.start { true }
        val lease = session.acquire()!!
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val stopping = CountDownLatch(1)
        val resourcesReleased = CountDownLatch(1)
        val workers = Executors.newFixedThreadPool(2)
        try {
            val inference = workers.submit {
                session.run(lease) {
                    entered.countDown()
                    assertTrue(release.await(3, TimeUnit.SECONDS))
                    assertEquals(1L, resourcesReleased.count)
                }
            }
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            val stop = workers.submit {
                stopping.countDown()
                session.stop { resourcesReleased.countDown() }
            }
            assertTrue(stopping.await(3, TimeUnit.SECONDS))
            assertFalse(stop.isDone)
            release.countDown()
            inference.get(3, TimeUnit.SECONDS)
            stop.get(3, TimeUnit.SECONDS)
            assertEquals(0L, resourcesReleased.count)
            assertFalse(session.isCurrent(lease))
        } finally {
            release.countDown()
            workers.shutdownNow()
        }
    }

    @Test fun callbackCanStopWithoutDeadlockingOrRemainingCurrent() {
        val session = FrameSession()
        session.start { true }
        val lease = session.acquire()!!
        session.run(lease) {
            session.stop {}
            assertFalse(session.isCurrent(lease))
            session.start { true }
            assertFalse(session.isCurrent(lease))
        }
        session.finish(lease)
    }
}
