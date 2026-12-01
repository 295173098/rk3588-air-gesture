package com.rk3588.gesturelib

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ShellProcessTest {
    private fun command(mode: String): List<String> {
        val executable = if (System.getProperty("os.name", "").startsWith("Windows")) "java.exe" else "java"
        return listOf(File(System.getProperty("java.home"), "bin/$executable").absolutePath,
            "-cp", File(checkNotNull(ProcessFixture::class.java.protectionDomain?.codeSource?.location).toURI()).absolutePath,
            ProcessFixture::class.java.name, mode)
    }

    @Test fun drainsOutputLargerThanThePipeBuffer() {
        val output = ShellProcess.run(command("output"), 5000)
        assertNotNull(output)
        assertTrue(output!!.contains("line 19999"))
    }

    @Test fun respectsTheConfiguredDeadline() {
        val started = System.nanoTime()
        assertNull(ShellProcess.run(command("sleep"), 250))
        assertTrue("Timed out command must not wait for its full sleep",
            (System.nanoTime() - started) / 1_000_000 < 5000)
    }
}
