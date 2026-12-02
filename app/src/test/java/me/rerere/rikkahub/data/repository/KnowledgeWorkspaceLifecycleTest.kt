package me.rerere.rikkahub.data.repository

import org.junit.Assert.assertFalse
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
