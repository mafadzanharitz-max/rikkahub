package me.rerere.workspace

import java.util.concurrent.TimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceBackgroundCommandTest {
    @Test
    fun timedOutKillRetainsRootfsLeaseUntilProcessWaitCompletes() {
        var leaseReleases = 0
        val delegate = object : WorkspaceBackgroundCommand {
            override val logPath = "/tmp/test.log"
            override fun waitFor(): Int = 0
            override fun outputSize(): Long = 0
            override fun readOutput(offset: Long, maxBytes: Int): ByteArray = ByteArray(0)
            override fun kill() {
                throw TimeoutException("process remains alive")
            }
        }
        val command = LeasedWorkspaceBackgroundCommand(delegate, AutoCloseable { leaseReleases++ })

        var timedOut = false
        try {
            command.kill()
        } catch (_: TimeoutException) {
            timedOut = true
        }

        assertTrue(timedOut)
        assertFalse("lease must remain held after an unsuccessful kill", leaseReleases > 0)
        assertEquals(0, command.waitFor())
        assertEquals(1, leaseReleases)
    }

    @Test
    fun interruptedWaitDoesNotReleaseRootfsLease() {
        var waitCalls = 0
        var leaseReleases = 0
        val delegate = object : WorkspaceBackgroundCommand {
            override val logPath = "/tmp/test.log"
            override fun waitFor(): Int {
                waitCalls++
                if (waitCalls == 1) throw InterruptedException("test interruption")
                return 0
            }
            override fun outputSize(): Long = 0
            override fun readOutput(offset: Long, maxBytes: Int): ByteArray = ByteArray(0)
            override fun kill() = Unit
        }
        val command = LeasedWorkspaceBackgroundCommand(delegate, AutoCloseable { leaseReleases++ })

        var interrupted = false
        try {
            command.waitFor()
        } catch (_: InterruptedException) {
            interrupted = true
        }

        assertTrue(interrupted)
        assertEquals("an interrupted wait must not release the lease", 0, leaseReleases)
        assertEquals(0, command.waitFor())
        assertEquals(1, leaseReleases)
    }
}
