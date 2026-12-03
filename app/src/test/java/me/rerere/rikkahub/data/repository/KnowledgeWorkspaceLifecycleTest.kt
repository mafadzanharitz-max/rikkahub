package me.rerere.rikkahub.data.repository

import me.rerere.workspace.WorkspaceStorageArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeWorkspaceLifecycleTest {
    @Test
    fun `workspace source can be saved while its owner exists`() {
        assertTrue(
            canSaveWorkspaceKnowledge(
                workspaceExists = true,
                sourceWorkspaceId = "workspace-a",
                workspaceId = "workspace-a",
            )
        )
    }

    @Test
    fun `workspace source cannot be saved after its owner is deleted`() {
        assertFalse(
            canSaveWorkspaceKnowledge(
                workspaceExists = false,
                sourceWorkspaceId = "workspace-a",
                workspaceId = "workspace-a",
            )
        )
    }

    @Test
    fun `workspace source cannot be saved into a different workspace scope`() {
        assertFalse(
            canSaveWorkspaceKnowledge(
                workspaceExists = true,
                sourceWorkspaceId = "workspace-b",
                workspaceId = "workspace-a",
            )
        )
    }

    @Test
    fun `global source cannot be saved through workspace ingestion`() {
        assertFalse(
            canSaveWorkspaceKnowledge(
                workspaceExists = true,
                sourceWorkspaceId = null,
                workspaceId = "workspace-a",
            )
        )
    }

    @Test
    fun `workspace source URI resolves its storage area and nested path`() {
        val location = parseWorkspaceKnowledgeFileLocation(
            workspaceId = "workspace-a",
            sourceUri = "workspace://workspace-a/FILES/docs/guide.md",
        )

        assertEquals("workspace-a", location?.workspaceId)
        assertEquals(WorkspaceStorageArea.FILES, location?.area)
        assertEquals("docs/guide.md", location?.path)
    }

    @Test
    fun `workspace source URI rejects another workspace scope`() {
        assertNull(
            parseWorkspaceKnowledgeFileLocation(
                workspaceId = "workspace-a",
                sourceUri = "workspace://workspace-b/FILES/docs/guide.md",
            )
        )
    }

    @Test
    fun `workspace source URI rejects unknown areas and empty paths`() {
        assertNull(parseWorkspaceKnowledgeFileLocation("workspace-a", "workspace://workspace-a/UNKNOWN/a.txt"))
        assertNull(parseWorkspaceKnowledgeFileLocation("workspace-a", "workspace://workspace-a/FILES/"))
    }

    @Test
    fun `chat source URI requires a valid conversation scope and managed file id`() {
        val location = parseChatKnowledgeFileLocation("conversation:chat-a", "chatfile://42")
        assertEquals("chat-a", location?.conversationId)
        assertEquals(42L, location?.fileId)
        assertNull(
            parseChatKnowledgeFileLocation("conversation:chat-b", "chatfile://0")
        )
        assertNull(parseChatKnowledgeFileLocation("workspace-a", "chatfile://42"))
    }

    @Test
    fun `supported document types can be indexed automatically after import`() {
        listOf("guide.pdf", "notes.docx", "slides.pptx", "book.epub", "readme.md", "data.json").forEach {
            assertTrue(isSupportedKnowledgeFileName(it))
        }
    }

    @Test
    fun `unsupported and extensionless files are not auto indexed`() {
        listOf("photo.png", "archive.zip", "README", "script.exe").forEach {
            assertFalse(isSupportedKnowledgeFileName(it))
        }
    }
}
