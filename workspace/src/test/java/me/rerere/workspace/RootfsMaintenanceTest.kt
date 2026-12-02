package me.rerere.workspace

import java.util.concurrent.TimeoutException
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RootfsMaintenanceTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun timeoutKeepsMaintenanceGateClosedUntilLeaseIsReleased() {
        val manager = WorkspaceManager(temporaryFolder.root)
        manager.ensureWorkspace("lease-test")
        val lease = manager.acquireRootfsLease("lease-test")
        val maintenance = manager.requestRootfsMaintenance("lease-test")
        var timedOut = false

        try {
            maintenance.awaitIdle(25)
        } catch (_: TimeoutException) {
            timedOut = true
        }

        assertTrue("active lease must cause a bounded maintenance timeout", timedOut)
        lease.close()
        maintenance.awaitIdle(1_000)
        maintenance.close()

        val nextLease = manager.acquireRootfsLease("lease-test")
        nextLease.close()
    }
}
