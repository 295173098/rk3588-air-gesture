package com.rk3588.gesturelib

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Drain output while waiting, so a full stdout pipe cannot bypass the timeout. */
internal object ShellProcess {
    private val readers = Executors.newCachedThreadPool { task ->
        Thread(task, "gesture-shell-output").apply { isDaemon = true }
    }

    fun run(command: List<String>, timeoutMs: Long): String? {
        require(timeoutMs > 0)
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val started = System.nanoTime()
        val output = readers.submit<String> { process.inputStream.bufferedReader().use { it.readText() } }
        try {
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) return null
            val remaining = TimeUnit.MILLISECONDS.toNanos(timeoutMs) - (System.nanoTime() - started)
            if (remaining <= 0) return null
            return try { output.get(remaining, TimeUnit.NANOSECONDS) }
                catch (_: java.util.concurrent.TimeoutException) { null }
        } finally {
            process.destroyForcibly()
            output.cancel(true)
        }
    }
}
