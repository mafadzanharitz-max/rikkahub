package me.rerere.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WorkspaceLayoutTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun rootfsMaintenanceBlocksNewLeasesUntilExistingLeaseIsReleased() {
        val manager = WorkspaceManager(baseDir = tempFolder.newFolder("rootfs-gate"))
        manager.ensureWorkspace("ws")
        val activeLease = manager.acquireRootfsLease("ws")
        val maintenance = manager.requestRootfsMaintenance("ws")
        val maintenanceIdle = java.util.concurrent.CountDownLatch(1)
        val newLeaseAttempting = java.util.concurrent.CountDownLatch(1)
        val newLeaseAcquired = java.util.concurrent.CountDownLatch(1)
        val newLease = java.util.concurrent.atomic.AtomicReference<RootfsLease?>()

        val maintenanceThread = Thread {
            maintenance.awaitIdle()
            maintenanceIdle.countDown()
        }.apply { start() }
        val newUserThread = Thread {
            newLeaseAttempting.countDown()
            val lease = manager.acquireRootfsLease("ws")
            newLease.set(lease)
            newLeaseAcquired.countDown()
        }.apply { start() }

        try {
            assertFalse(maintenanceIdle.await(100, java.util.concurrent.TimeUnit.MILLISECONDS))
            assertTrue(newLeaseAttempting.await(2, java.util.concurrent.TimeUnit.SECONDS))
            assertFalse(newLeaseAcquired.await(100, java.util.concurrent.TimeUnit.MILLISECONDS))

            activeLease.close()
            assertTrue(maintenanceIdle.await(2, java.util.concurrent.TimeUnit.SECONDS))
            maintenance.close()
            assertTrue(newLeaseAcquired.await(2, java.util.concurrent.TimeUnit.SECONDS))
        } finally {
            activeLease.close()
            maintenance.close()
            maintenanceThread.join(2_000)
            newUserThread.join(2_000)
            newLease.get()?.close()
        }
    }

    @Test
    fun workspaceInitializationWaitsUntilMaintenanceReleasesAdmission() {
        val baseDir = tempFolder.newFolder("workspace-init-gate")
        val manager = WorkspaceManager(baseDir = baseDir)
        val maintenance = manager.requestRootfsMaintenance("ws")
        val finished = java.util.concurrent.CountDownLatch(1)
        val failure = java.util.concurrent.atomic.AtomicReference<Throwable?>()

        val userThread = Thread {
            try {
                manager.withRootfsLease("ws") {
                    manager.ensureWorkspace("ws")
                }
            } catch (error: Throwable) {
                failure.set(error)
            } finally {
                finished.countDown()
            }
        }.apply { start() }

        try {
            assertFalse(manager.workspaceDir("ws").exists())
            assertFalse(finished.await(100, java.util.concurrent.TimeUnit.MILLISECONDS))
            assertFalse(manager.workspaceDir("ws").exists())

            maintenance.close()
            assertTrue(finished.await(2, java.util.concurrent.TimeUnit.SECONDS))
            failure.get()?.let { throw AssertionError("Workspace initialization failed", it) }
            assertTrue(manager.filesDir("ws").isDirectory)
            assertTrue(manager.linuxDir("ws").isDirectory)
            assertTrue(manager.tempDir("ws").isDirectory)
        } finally {
            maintenance.close()
            userThread.join(2_000)
        }
    }

    @Test
    fun deeperApprovalMountOverridesWritableParent() {
        val manager = WorkspaceManager(baseDir = tempFolder.newFolder("workspaces"))
        val layout = manager.layout(
            listOf(
                WorkspaceBindMount(File("/storage/emulated/0"), "/storage/emulated/0", writable = true),
                WorkspaceBindMount(File("/storage/emulated/0/Documents"), "/storage/emulated/0/Documents"),
                WorkspaceBindMount(
                    File("/storage/emulated/0/Documents/w"),
                    "/storage/emulated/0/Documents/w",
                    writable = true
                ),
            )
        )

        assertTrue(layout.isWritable("/storage/emulated/0/Download/a.txt"))
        assertFalse(layout.isWritable("/storage/emulated/0/Documents"))
        assertFalse(layout.isWritable("/storage/emulated/0/Documents/a.txt"))
        assertTrue(layout.isWritable("/storage/emulated/0/Documents/w/a.txt"))
        // 前缀相同但不是子目录
        assertTrue(layout.isWritable("/storage/emulated/0/Documents2/a.txt"))
    }

    @Test
    fun dotSegmentsCannotEscapeWritableRoots() {
        val layout = WorkspaceLayout(
            workspaceDir = "/workspace",
            writableRoots = listOf("/workspace", "/storage/emulated/0"),
            approvalRoots = listOf("/storage/emulated/0/Documents"),
        )

        assertTrue(layout.isWritable("/workspace/./a/../b.txt"))
        assertFalse(layout.isWritable("/workspace/../etc/passwd"))
        assertFalse(layout.isWritable("/storage/emulated/0/x/../Documents/a.txt"))
        assertFalse(layout.isWritable("/../workspace/a.txt"))
    }

    @Test
    fun dotSegmentWorkspaceRootsAreRejectedBeforeFilesystemAccess() {
        val baseDir = tempFolder.newFolder("workspace-root-validation")
        val manager = WorkspaceManager(baseDir = baseDir)

        assertThrows(IllegalArgumentException::class.java) {
            manager.ensureWorkspace(".")
        }
        assertThrows(IllegalArgumentException::class.java) {
            manager.ensureWorkspace("..")
        }
        assertFalse(File(baseDir, "files").exists())
        assertFalse(File(baseDir, "linux").exists())
        assertFalse(File(baseDir.parentFile, "files").exists())
        assertFalse(File(baseDir.parentFile, "linux").exists())
    }

    @Test
    fun commandsFailWhenWorkspaceMountIsUnavailable() {
        val manager = WorkspaceManager(baseDir = tempFolder.newFolder("workspaces"))
        manager.ensureWorkspace("ws")
        val missing = listOf(
            WorkspaceBindMount(File(tempFolder.root, "missing"), "/storage/emulated/0/missing"),
        )

        val error = assertThrows(WorkspaceMountUnavailableException::class.java) {
            manager.executeCommand("ws", "true", extraMounts = missing)
        }
        assertEquals(listOf("/storage/emulated/0/missing"), error.targets)
        assertTrue(error.message!!.contains("/storage/emulated/0/missing"))
        assertThrows(WorkspaceMountUnavailableException::class.java) {
            manager.terminalLaunch("ws", shellCompatibilityMode = false, extraMounts = missing)
        }
    }
}
