package me.rerere.workspace

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** 本机上的工作区: 文件落在 [WorkspaceManager] 管理的目录下, 命令在 PRoot Rootfs 内执行 */
class LocalWorkspaceBackend(
    private val manager: WorkspaceManager,
    private val root: String,
    private val shellCompatibilityMode: Boolean = false,
    /** 该工作区自己的挂载, 叠加在 [WorkspaceManager] 的全局挂载表之后 */
    private val extraMounts: List<WorkspaceBindMount> = emptyList(),
) : WorkspaceBackend {
    override val layout: WorkspaceLayout = manager.layout(extraMounts)

    override fun shell(): String = manager.rootfsShell(root)

    override fun listFiles(area: WorkspaceStorageArea, path: String): List<WorkspaceFileEntry> =
        manager.withRootfsLease(root) {
            manager.ensureWorkspace(root)
            manager.listFiles(root, path, area, extraMounts)
        }

    override fun readText(path: String): String =
        manager.withRootfsLease(root) { manager.ensureWorkspace(root); manager.readText(root, path) }

    override fun writeText(path: String, text: String, overwrite: Boolean): WorkspaceFileEntry =
        manager.withRootfsLease(root) { manager.ensureWorkspace(root); manager.writeText(root, path, text, overwrite) }

    override fun importFile(
        area: WorkspaceStorageArea,
        destinationPath: String,
        fileName: String,
        inputStream: InputStream,
    ): WorkspaceFileEntry = manager.withRootfsLease(root) {
        manager.ensureWorkspace(root)
        manager.importFile(root, destinationPath, area, fileName, inputStream)
    }

    override fun fileSize(area: WorkspaceStorageArea, path: String): Long =
        manager.withRootfsLease(root) { manager.fileSize(root, path, area) }

    override fun exportFile(area: WorkspaceStorageArea, path: String, outputStream: OutputStream) =
        manager.withRootfsLease(root) { manager.exportFile(root, path, area, outputStream) }

    override fun deleteFile(area: WorkspaceStorageArea, path: String, recursive: Boolean): Boolean =
        manager.withRootfsLease(root) { manager.deleteFile(root, path, recursive, area) }

    override fun absoluteFileSize(path: String): Long =
        manager.withRootfsLease(root) { manager.ensureWorkspace(root); manager.rootfsFileSize(root, path, extraMounts) }

    override fun exportAbsoluteFile(path: String, outputStream: OutputStream) =
        manager.withRootfsLease(root) { manager.ensureWorkspace(root); manager.exportRootfsFile(root, path, outputStream, extraMounts) }

    override fun isWritableAbsolutePath(path: String): Boolean =
        manager.isWritableRootfsPath(root, path, extraMounts)

    // 未获批准的写入只允许落在解析后的 writable root, 并使用宿主机 canonical 路径写入。
    // 已批准的写入保留 PRoot 语义, 以支持用户明确授权的 RootFS 内部路径。
    override fun writeAbsoluteText(
        path: String,
        text: String,
        overwrite: Boolean,
        approved: Boolean,
    ): WorkspaceFileEntry {
        if (!approved) {
            return manager.withRootfsLease(root) {
                manager.ensureWorkspace(root)
                manager.writeWritableRootfsText(root, path, text, overwrite, extraMounts)
            }
        }
        val pathArg = path.shellQuote()
        val result = runCommand(
            action = "Write file",
            command = """
                if [ -e $pathArg ] && [ ${if (overwrite) 0 else 1} = 1 ]; then
                  printf '%s\n' ${"File already exists: $path".shellQuote()} >&2
                  exit 1
                fi
                if [ -e $pathArg ] && [ ! -f $pathArg ]; then
                  printf '%s\n' ${"Path is not a file: $path".shellQuote()} >&2
                  exit 1
                fi
                parent=${'$'}(dirname -- $pathArg) || exit 1
                mkdir -p -- "${'$'}parent" || exit 1
                cat > $pathArg || exit 1
                if [ -d $pathArg ]; then entry_type=d; else entry_type=f; fi
                entry_size=${'$'}(stat -c '%s' -- $pathArg) || exit 1
                entry_mtime=${'$'}(stat -c '%Y' -- $pathArg) || exit 1
                printf '%s\0%s\0%s\0%s\0' "${'$'}entry_type" "${'$'}entry_size" "${'$'}entry_mtime" $pathArg
            """.trimIndent(),
            stdin = text.toByteArray(Charsets.UTF_8),
        )
        return result.stdout.parseEntry()
    }

    override fun localFile(area: WorkspaceStorageArea, path: String): File =
        manager.withRootfsLease(root) { manager.ensureWorkspace(root); manager.resolveFile(root, path, area) }

    override fun localAbsoluteFile(path: String): File = manager.resolveRootfsFile(root, path, extraMounts)

    override fun executeCommand(
        command: String,
        cwd: String,
        timeoutMillis: Long,
        stdin: ByteArray?,
    ): WorkspaceCommandResult {
        return manager.executeCommand(
            root = root,
            command = command,
            cwd = cwd,
            timeoutMillis = timeoutMillis,
            stdin = stdin,
            shellCompatibilityMode = shellCompatibilityMode,
            extraMounts = extraMounts,
        )
    }

    override fun startBackgroundCommand(command: String, cwd: String, id: String): WorkspaceBackgroundCommand {
        return manager.startBackgroundCommand(root, command, cwd, id, shellCompatibilityMode, extraMounts)
    }

    private fun runCommand(action: String, command: String, stdin: ByteArray?): WorkspaceCommandResult {
        val result = executeCommand(command, cwd = "", WorkspaceManager.DEFAULT_COMMAND_TIMEOUT_MS, stdin)
        if (result.timedOut) {
            error("$action timed out")
        }
        if (result.exitCode != 0) {
            val message = result.stderr.ifBlank { result.stdout }.trim()
            error(if (message.isBlank()) "$action failed with exit code ${result.exitCode}" else message)
        }
        if (result.truncated) {
            error("$action output is too large")
        }
        return result
    }

    private fun String.parseEntry(): WorkspaceFileEntry {
        val fields = split('\u0000').dropLastWhile { it.isEmpty() }
        require(fields.size == 4) { "Invalid file metadata output" }
        val (type, size, mtime, path) = fields
        return WorkspaceFileEntry(
            path = path,
            name = path.trimEnd('/').substringAfterLast('/').ifBlank { "/" },
            isDirectory = type == "d",
            sizeBytes = size.toLongOrNull() ?: error("Invalid file size: $size"),
            updatedAt = (mtime.toLongOrNull() ?: error("Invalid file mtime: $mtime")) * 1_000L,
        )
    }
}
