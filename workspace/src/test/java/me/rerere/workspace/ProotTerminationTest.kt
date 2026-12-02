package me.rerere.workspace

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProotTerminationTest {
    private companion object {
        const val TEST_SIGTERM = 15
        const val TEST_SIGKILL = 9
    }

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun missingHostPidOnlyTerminatesLauncher() {
        val process = FakeProcess()
        val shellPidFile = File(temporaryFolder.root, "guest.pid")
        val prootPidFile = File(temporaryFolder.root, "proot.pid")
        val sentSignals = mutableListOf<Pair<Int, Int>>()

        terminateProot(
            process = process,
            shellPidFile = shellPidFile,
            prootPidFile = prootPidFile,
            procRoot = File(temporaryFolder.root, "proc"),
            sendSignal = { pid, signal -> sentSignals += pid to signal },
        )

        assertFalse(process.alive)
        assertTrue(process.forceKilled)
        assertTrue(sentSignals.isEmpty())
    }

    @Test
    fun terminationTimesOutWithoutReleasingControlOfLiveTracer() {
        val process = FakeProcess(waitDelayMs = 2)
        val shellPidFile = File(temporaryFolder.root, "guest-timeout.pid").apply { writeText("101 42") }
        val prootPidFile = File(temporaryFolder.root, "proot-timeout.pid").apply { writeText("42") }
        val procRoot = File(temporaryFolder.root, "proc-timeout").apply { mkdirs() }
        File(procRoot, "101").apply { mkdirs() }
        File(procRoot, "101/status").writeText("Name:\tshell\nTracerPid:\t42\n")
        val sentSignals = mutableListOf<Pair<Int, Int>>()
        var timedOut = false

        try {
            terminateProot(
                process = process,
                shellPidFile = shellPidFile,
                prootPidFile = prootPidFile,
                procRoot = procRoot,
                sigterm = TEST_SIGTERM,
                sigkill = TEST_SIGKILL,
                sendSignal = { pid, signal -> sentSignals += pid to signal },
                maxDurationMillis = 35,
            )
        } catch (_: java.util.concurrent.TimeoutException) {
            timedOut = true
        }

        assertTrue("termination must report a bounded timeout", timedOut)
        assertTrue("the tracer must remain alive while it still owns tracees", process.alive)
        assertFalse("the tracer must not be force-killed with tracees attached", process.forceKilled)
        assertTrue(sentSignals.isNotEmpty())
        assertTrue(sentSignals.all { it == (101 to TEST_SIGKILL) })
    }

    @Test
    fun hostPidAllowsTraceesToBeKilledBeforeTracerExits() {
        val process = FakeProcess()
        val shellPidFile = File(temporaryFolder.root, "guest.pid").apply { writeText("101 42") }
        val prootPidFile = File(temporaryFolder.root, "proot.pid").apply { writeText("42") }
        val procRoot = File(temporaryFolder.root, "proc").apply { mkdirs() }
        File(procRoot, "101").apply { mkdirs() }
        File(procRoot, "101/status").writeText("Name:\tshell\nTracerPid:\t42\n")
        File(procRoot, "102").apply { mkdirs() }
        File(procRoot, "102/status").writeText("Name:\tchild\nTracerPid:\t42\n")
        val sentSignals = mutableListOf<Pair<Int, Int>>()
        val tracerAliveWhenSignaled = mutableListOf<Boolean>()

        terminateProot(
            process = process,
            shellPidFile = shellPidFile,
            prootPidFile = prootPidFile,
            graceMillis = 1,
            procRoot = procRoot,
            sigterm = TEST_SIGTERM,
            sigkill = TEST_SIGKILL,
            sendSignal = { pid, signal ->
                sentSignals += pid to signal
                tracerAliveWhenSignaled += process.alive
                if (signal == TEST_SIGKILL) {
                    // A tracee disappears when killed; the tracer exits only after
                    // its final tracee is gone, matching waitpid(ECHILD) in PRoot.
                    File(procRoot, pid.toString()).deleteRecursively()
                    if (procRoot.listFiles().orEmpty().none { it.name.toIntOrNull() != null }) {
                        process.alive = false
                    }
                }
            },
        )

        assertTrue(sentSignals.contains(102 to TEST_SIGTERM))
        val diagnosticShellPid = shellPidFile.readText()
            .trim()
            .split(Regex("\\s+"))
            .firstOrNull()
            ?.toIntOrNull()
        assertFalse(
            "shellPidFile=${shellPidFile.readText()}, parsedShellPid=$diagnosticShellPid, signals=$sentSignals",
            sentSignals.contains(101 to TEST_SIGTERM),
        )
        assertTrue(
            sentSignals.containsAll(
                setOf(
                    101 to TEST_SIGKILL,
                    102 to TEST_SIGKILL,
                ),
            ),
        )
        assertTrue(tracerAliveWhenSignaled.all { it })
        assertFalse(process.forceKilled)
        assertFalse(process.alive)
    }

    private class FakeProcess(private val waitDelayMs: Long = 0) : Process() {
        @Volatile
        var alive = true
        var forceKilled = false

        override fun getOutputStream(): OutputStream = ByteArrayOutputStream()
        override fun getInputStream() = ByteArrayInputStream(ByteArray(0))
        override fun getErrorStream() = ByteArrayInputStream(ByteArray(0))
        override fun waitFor(): Int {
            alive = false
            return 0
        }
        override fun exitValue(): Int {
            check(!alive)
            return 0
        }
        override fun destroy() {
            alive = false
        }
        override fun destroyForcibly(): Process {
            forceKilled = true
            alive = false
            return this
        }
        override fun isAlive(): Boolean = alive
        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
            if (alive && waitDelayMs > 0) {
                Thread.sleep(minOf(waitDelayMs, unit.toMillis(timeout).coerceAtLeast(1)))
            }
            return !alive
        }
    }
}
