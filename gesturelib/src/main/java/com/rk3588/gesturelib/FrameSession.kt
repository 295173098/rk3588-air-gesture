package com.rk3588.gesturelib

/** Serializes inference/lifecycle and rejects work queued by an earlier start. */
internal class FrameSession {
    class Lease internal constructor(internal val generation: Long)

    @Volatile var active = false
        private set
    private var generation = 0L
    @Volatile private var pending: Lease? = null

    @Synchronized fun start(initialize: () -> Boolean): Boolean {
        if (active) return true
        if (!initialize()) return false
        generation++
        active = true
        return true
    }

    @Synchronized fun stop(release: () -> Unit) {
        active = false
        generation++
        release()
    }

    fun acquire(): Lease? {
        if (!active || pending != null) return null
        return synchronized(this) {
            if (!active || pending != null) null
            else Lease(generation).also { pending = it }
        }
    }

    @Synchronized fun isCurrent(lease: Lease) = active && lease.generation == generation

    @Synchronized fun run(lease: Lease, work: () -> Unit) {
        if (isCurrent(lease)) work()
    }

    @Synchronized fun finish(lease: Lease) {
        if (pending === lease) pending = null
    }

    @Synchronized fun <T> exclusive(work: () -> T): T = work()
}
