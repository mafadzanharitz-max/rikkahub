package me.rerere.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class RootfsPathResolutionTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var skillsDir: File
    private lateinit var manager: WorkspaceManager

    private val root = "test-workspace"

    private fun createManager(): WorkspaceManager {
        skillsDir = tempFolder.newFolder("skills")
        val uploadDir = tempFolder.newFolder("upload")
        return WorkspaceManager(
            baseDir = tempFolder.newFolder("workspaces"),
            bindMounts = listOf(
                WorkspaceBindMount(source = skillsDir, target = "/skills"),
                WorkspaceBindMount(source = uploadDir, target = "/upload"),
            ),
        ).also { it.ensureWorkspace(root) }
    }

    @Test
    fun readsFileWrittenThroughBindMountPath() {
        manager = createManager()
        File(skillsDir, "issue-1561").mkdirs()
        File(skillsDir, "issue-1561/SKILL.md").writeText("---\nversion: before\n---\n")

        val size = manager.rootfsFileSize(root, "/skills/issue-1561/SKILL.md")
        val buffer = ByteArrayOutputStream(size.toInt())
        manager.exportRootfsFile(root, "/skills/issue-1561/SKILL.md", buffer)

        assertEquals("---\nversion: before\n---\n", buffer.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun bindMountTargetDoesNotMatchLongerSiblingPrefix() {
        val skills = tempFolder.newFolder("skills-src")
        val skillsets = tempFolder.newFolder("skillsets-src")
        val manager = WorkspaceManager(
            baseDir = tempFolder.newFolder("workspaces"),
            bindMounts = listOf(
                WorkspaceBindMount(source = skills, target = "/skills"),
                WorkspaceBindMount(source = skillsets, target = "/skillsets"),
            ),
        ).also { it.ensureWorkspace(root) }

        assertEquals(skills, manager.resolveRootfsPath(root, "/skills/a.md").rootDir)
        assertEquals(skillsets, manager.resolveRootfsPath(root, "/skillsets/a.md").rootDir)
    }

    @Test
    fun extraMountsResolveAndCountAsWritableOnlyWhenPassed() {
        manager = createManager()
        val documents = tempFolder.newFolder("documents")
        File(documents, "a.txt").writeText("from storage")
        val extra = listOf(
            WorkspaceBindMount(source = documents, target = "/storage/emulated/0/Documents", writable = true),
        )

        val location = manager.resolveRootfsPath(root, "/storage/emulated/0/Documents/a.txt", extra)
        assertEquals(documents, location.rootDir)
        assertEquals("a.txt", location.relativePath)
        assertEquals(12L, manager.rootfsFileSize(root, "/storage/emulated/0/Documents/a.txt", extra))
        assertTrue(manager.layout(extra).isWritable("/storage/emulated/0/Documents/a.txt"))

        // 不传工作区挂载时落到 Rootfs 目录, 其他工作区看不到
        assertEquals(
            manager.linuxDir(root),
            manager.resolveRootfsPath(root, "/storage/emulated/0/Documents/a.txt").rootDir
        )
        assertTrue(!manager.layout().isWritable("/storage/emulated/0/Documents/a.txt"))
    }

    @Test
    fun workspacePathStillResolvesToFilesArea() {
        manager = createManager()
        File(manager.filesDir(root), "notes.txt").writeText("hello")

        val location = manager.resolveRootfsPath(root, "/workspace/notes.txt")
        assertEquals(manager.filesDir(root), location.rootDir)
        assertEquals("notes.txt", location.relativePath)

        val buffer = ByteArrayOutputStream()
        manager.exportRootfsFile(root, "/workspace/notes.txt", buffer)
        assertEquals("hello", buffer.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun unknownAbsolutePathFallsBackToRootfsInterior() {
        manager = createManager()
        File(manager.linuxDir(root), "etc").mkdirs()
        File(manager.linuxDir(root), "etc/hostname").writeText("rikkahub\n")

        val buffer = ByteArrayOutputStream()
        manager.exportRootfsFile(root, "/etc/hostname", buffer)
        assertEquals("rikkahub\n", buffer.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun traversalOutOfBindMountIsRejected() {
        manager = createManager()
        tempFolder.newFile("secret.txt").writeText("secret")

        val error = assertThrows(IllegalArgumentException::class.java) {
            manager.rootfsFileSize(root, "/skills/../secret.txt")
        }
        assertTrue(error.message!!.contains("escapes workspace root"))
    }

    @Test
    fun writableApprovalUsesResolvedSymlinkTargetAndRechecksBeforeWrite() {
        manager = createManager()
        val files = manager.filesDir(root)
        val safeDir = File(files, "safe").apply { mkdirs() }
        val outsideDir = tempFolder.newFolder("outside-write-target")
        val alias = File(files, "alias")
        Files.createSymbolicLink(alias.toPath(), safeDir.toPath())

        assertTrue(manager.isWritableRootfsPath(root, "/workspace/alias/new.txt"))
        manager.writeWritableRootfsText(root, "/workspace/alias/new.txt", "inside", overwrite = true)
        assertEquals("inside", File(safeDir, "new.txt").readText())

        Files.delete(alias.toPath())
        Files.createSymbolicLink(alias.toPath(), outsideDir.toPath())
        assertFalse(manager.isWritableRootfsPath(root, "/workspace/alias/escaped.txt"))
        assertThrows(IllegalArgumentException::class.java) {
            manager.writeWritableRootfsText(root, "/workspace/alias/escaped.txt", "outside", overwrite = true)
        }
        assertFalse(File(outsideDir, "escaped.txt").exists())
    }

    @Test
    fun symlinkIntoNestedApprovalMountRequiresApproval() {
        val parent = tempFolder.newFolder("storage-parent")
        val documents = File(parent, "Documents").apply { mkdirs() }
        val manager = WorkspaceManager(
            baseDir = tempFolder.newFolder("symlink-approval-workspaces"),
            bindMounts = listOf(
                WorkspaceBindMount(parent, "/storage/emulated/0", writable = true),
                WorkspaceBindMount(documents, "/storage/emulated/0/Documents", writable = false),
            ),
        ).also { it.ensureWorkspace(root) }
        Files.createSymbolicLink(File(parent, "alias").toPath(), documents.toPath())

        assertFalse(
            manager.isWritableRootfsPath(root, "/storage/emulated/0/alias/secret.txt")
        )
    }

    @Test
    fun finalSymlinkOutsideWorkspaceCannotBeWrittenWithoutApproval() {
        manager = createManager()
        val outside = File(tempFolder.newFolder("outside-final-link"), "target.txt")
        outside.writeText("original")
        Files.createSymbolicLink(File(manager.filesDir(root), "linked.txt").toPath(), outside.toPath())

        assertFalse(manager.isWritableRootfsPath(root, "/workspace/linked.txt"))
        assertThrows(IllegalArgumentException::class.java) {
            manager.writeWritableRootfsText(root, "/workspace/linked.txt", "blocked", overwrite = true)
        }
        assertEquals("original", outside.readText())
    }

    @Test
    fun danglingSymlinkCannotRedirectWorkspaceWriteOutsideRoot() {
        manager = createManager()
        val outside = File(tempFolder.root, "not-created-outside")
        Files.createSymbolicLink(File(manager.filesDir(root), "dangling").toPath(), outside.toPath())

        assertFalse(manager.isWritableRootfsPath(root, "/workspace/dangling/new.txt"))
        assertThrows(IllegalArgumentException::class.java) {
            manager.writeWritableRootfsText(root, "/workspace/dangling/new.txt", "blocked", overwrite = true)
        }
        assertFalse(outside.exists())
        assertThrows(IllegalArgumentException::class.java) {
            manager.writeText(root, "dangling/new.txt", "blocked", overwrite = true)
        }
    }

    @Test
    fun kernelFilesystemPathIsRejectedWithHint() {
        manager = createManager()

        val error = assertThrows(IllegalStateException::class.java) {
            manager.rootfsFileSize(root, "/proc/version")
        }
        assertTrue(error.message!!.contains("workspace_shell"))
    }

    @Test
    fun missingFileReportsOriginalAbsolutePath() {
        manager = createManager()

        val error = assertThrows(IllegalArgumentException::class.java) {
            manager.rootfsFileSize(root, "/skills/missing/SKILL.md")
        }
        assertEquals("File does not exist: /skills/missing/SKILL.md", error.message)
    }

    @Test
    fun directoryPathIsNotReadableAsFile() {
        manager = createManager()
        File(skillsDir, "issue-1561").mkdirs()

        val error = assertThrows(IllegalArgumentException::class.java) {
            manager.rootfsFileSize(root, "/skills/issue-1561")
        }
        assertEquals("Path is not a file: /skills/issue-1561", error.message)
    }
}
