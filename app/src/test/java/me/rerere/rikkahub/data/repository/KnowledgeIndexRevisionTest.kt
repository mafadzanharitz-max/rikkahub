package me.rerere.rikkahub.data.repository

import me.rerere.rikkahub.data.db.entity.KnowledgeSourceEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeIndexRevisionTest {
    private fun source(
        sourceUri: String = "upload/document.pdf",
        workspaceId: String? = "workspace-a",
        contentSha256: String = "sha-a",
    ) = KnowledgeSourceEntity(
        id = "source-1",
        sourceUri = sourceUri,
        workspaceId = workspaceId,
        displayName = "Document",
        mimeType = "application/pdf",
        sizeBytes = 128,
        contentSha256 = contentSha256,
        createdAt = 1L,
        updatedAt = 1L,
    ).copy(scopeKey = knowledgeScopeKey(workspaceId))

    @Test
    fun `accepts the same source revision`() {
        assertTrue(isSameKnowledgeIndexRevision(source(), source()))
    }

    @Test
    fun `rejects indexing after source content changes`() {
        assertFalse(isSameKnowledgeIndexRevision(source(contentSha256 = "sha-new"), source()))
    }

    @Test
    fun `rejects indexing after source scope changes`() {
        assertFalse(isSameKnowledgeIndexRevision(source(workspaceId = "workspace-b"), source()))
    }

    @Test
    fun `rejects indexing after source uri changes`() {
        assertFalse(isSameKnowledgeIndexRevision(source(sourceUri = "upload/renamed.pdf"), source()))
    }

    @Test
    fun `allows publishing a new source only when no previous source exists`() {
        assertTrue(canReplaceKnowledgeIndexRevision(current = null, expected = null))
        assertFalse(canReplaceKnowledgeIndexRevision(current = source(), expected = null))
    }

    @Test
    fun `allows publishing over the exact previous source revision`() {
        assertTrue(canReplaceKnowledgeIndexRevision(current = source(), expected = source()))
    }

    @Test
    fun `rejects publishing when the source changed during extraction`() {
        assertFalse(
            canReplaceKnowledgeIndexRevision(
                current = source(contentSha256 = "sha-newer"),
                expected = source(),
            )
        )
    }

    @Test
    fun `rejects publishing when the previous source disappeared`() {
        assertFalse(canReplaceKnowledgeIndexRevision(current = null, expected = source()))
    }
}
