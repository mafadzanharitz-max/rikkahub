package me.rerere.workspace

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.util.concurrent.TimeUnit

private const val KILL_ROUNDS = 10
private const val KILL_ROUND_WAIT_MS = 200L
private const val PID_WAIT_MS = 1_000L
private const val FINAL_KILL_WAIT_MS = 200L

/**
 * Terminate PRoot while it is still alive so its ptraced guest processes cannot escape.
 * The host-side PID file is written before exec replaces the launcher with PRoot;
 * the guest-side file only supplies the initial shell PID for graceful termination.
 */
internal fun terminateProot(
    process: Process,
    shellPidFile: File,
    prootPidFile: File,
    graceMillis: Long = 0,
    procRoot: File = File("/proc"),
    sendSignal: (Int, Int) -> Unit = ::signal,
    sigterm: Int = OsConstants.SIGTERM,
    sigkill: Int = OsConstants.SIGKILL,
    maxDurationMillis: Long = 15_000L,
) {
    require(maxDurationMillis > 0) { "maxDurationMillis must be positive" }
    val deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(maxDurationMillis)
    fun remainingMillis(): Long {
        val remainingNanos = deadlineNanos - System.nanoTime()
        if (remainingNanos <= 0) {
            throw java.util.concurrent.TimeoutException(
                "Timed out terminating PRoot; process remains alive and its RootFS lease must be retained."
            )
        }
        return TimeUnit.NANOSECONDS.toMillis(remainingNanos).coerceAtLeast(1L)
    }
    fun awaitExitWithinDeadline() {
        while (process.isAlive) {
            if (process.waitFor(remainingMillis(), TimeUnit.MILLISECONDS)) return
        }
    }

    val prootPid = readPid(process, prootPidFile)
    if (prootPid == null) {
        // The host launcher writes this before exec. If absent, PRoot was never entered,
        // so forcibly ending the launcher cannot orphan PRoot tracees.
        process.destroyForcibly()
        awaitExitWithinDeadline()
        return
    }

    val shellPid = readShellPid(shellPidFile)
    if (graceMillis > 0) {
        val tracees = traceesOf(prootPid, procRoot)
        val gracefulTargets = tracees.filter { it != shellPid }
        (gracefulTargets.ifEmpty { tracees }).forEach { sendSignal(it, sigterm) }
        if (process.waitFor(minOf(graceMillis, remainingMillis()), TimeUnit.MILLISECONDS)) return
    }

    repeat(KILL_ROUNDS) {
        traceesOf(prootPid, procRoot).forEach { sendSignal(it, sigkill) }
        if (process.waitFor(minOf(KILL_ROUND_WAIT_MS, remainingMillis()), TimeUnit.MILLISECONDS)) return
    }

    // Never kill the tracer while it still owns tracees: SIGKILL on PRoot would
    // detach them. Keep asking the live tracer to kill its tracees instead.
    while (process.isAlive) {
        val tracees = traceesOf(prootPid, procRoot)
        if (tracees.isEmpty()) {
            process.destroyForcibly()
            awaitExitWithinDeadline()
            return
        }
        tracees.forEach { sendSignal(it, sigkill) }
        process.waitFor(minOf(FINAL_KILL_WAIT_MS, remainingMillis()), TimeUnit.MILLISECONDS)
    }
}

private fun readPid(process: Process, pidFile: File): Int? {
    val deadline = System.currentTimeMillis() + PID_WAIT_MS
    while (true) {
        readPidFile(pidFile)?.let { return it }
        if (!process.isAlive || System.currentTimeMillis() > deadline) return null
        Thread.sleep(50)
    }
}

private fun readPidFile(file: File): Int? =
    runCatching { file.readText().trim().toIntOrNull()?.takeIf { it > 0 } }.getOrNull()

private fun readShellPid(file: File): Int? =
    runCatching {
        file.readText().trim().split(Regex("\\s+")).firstOrNull()?.toIntOrNull()?.takeIf { it > 0 }
    }.getOrNull()

/** Processes currently ptraced by PRoot, including daemonized guest descendants. */
private fun traceesOf(tracerPid: Int, procRoot: File): List<Int> =
    procRoot.listFiles().orEmpty().mapNotNull { dir ->
        val pid = dir.name.toIntOrNull() ?: return@mapNotNull null
        val tracer = runCatching {
            File(dir, "status").useLines { lines ->
                lines.firstOrNull { it.startsWith("TracerPid:") }
                    ?.substringAfter(':')?.trim()?.toIntOrNull()
            }
        }.getOrNull()
        pid.takeIf { tracer == tracerPid }
    }

private fun signal(pid: Int, signal: Int) {
    try {
        Os.kill(pid, signal)
    } catch (_: ErrnoException) {
        // The process may have exited between scanning /proc and sending the signal.
    }
}
