package me.rerere.workspace

import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 在后台运行的命令, stdout 与 stderr 合并写入日志文件。
 *
 * 方法都是阻塞 IO, 调用方负责切到 IO 线程。
 */
interface WorkspaceBackgroundCommand {
    /** 日志文件在执行环境内的绝对路径, 模型可以用 shell 直接读取 */
    val logPath: String

    /** 阻塞到命令退出, 返回退出码 */
    fun waitFor(): Int

    /** 日志当前的字节数 */
    fun outputSize(): Long

    /** 从 [offset] 起读取至多 [maxBytes] 字节的日志 */
    fun readOutput(offset: Long, maxBytes: Int): ByteArray

    /** 终止命令及其派生的所有进程, 阻塞到进程退出 */
    fun kill()
}

/** PRoot 内的后台命令; 终止方式见 [terminateProot] */
internal class ProotBackgroundCommand(
    private val process: Process,
    private val logFile: File,
    override val logPath: String,
    private val shellPidFile: File,
    private val prootPidFile: File,
) : WorkspaceBackgroundCommand {
    override fun waitFor(): Int = try {
        process.waitFor()
    } finally {
        cleanupPidFiles()
    }

    override fun outputSize(): Long = logFile.length()

    override fun readOutput(offset: Long, maxBytes: Int): ByteArray {
        if (!logFile.isFile) return ByteArray(0)
        return RandomAccessFile(logFile, "r").use { file ->
            val available = (file.length() - offset).coerceAtLeast(0)
            val buffer = ByteArray(minOf(available, maxBytes.toLong()).toInt())
            file.seek(offset)
            file.readFully(buffer)
            buffer
        }
    }

    override fun kill() {
        terminateProot(process, shellPidFile, prootPidFile, TERMINATE_GRACE_MS)
        if (!process.isAlive) cleanupPidFiles()
    }

    private fun cleanupPidFiles() {
        shellPidFile.delete()
        prootPidFile.delete()
    }

    private companion object {
        const val TERMINATE_GRACE_MS = 3_000L
    }
}


/** Keeps the workspace lease until the background process has actually exited. */
internal class LeasedWorkspaceBackgroundCommand(
    private val delegate: WorkspaceBackgroundCommand,
    private val lease: AutoCloseable,
) : WorkspaceBackgroundCommand {
    private val released = AtomicBoolean(false)
    override val logPath: String get() = delegate.logPath
    override fun waitFor(): Int = try {
        delegate.waitFor()
    } finally {
        release()
    }
    override fun outputSize(): Long = delegate.outputSize()
    override fun readOutput(offset: Long, maxBytes: Int): ByteArray = delegate.readOutput(offset, maxBytes)
    override fun kill() {
        delegate.kill()
        release()
    }
    private fun release() {
        if (released.compareAndSet(false, true)) lease.close()
    }
}
