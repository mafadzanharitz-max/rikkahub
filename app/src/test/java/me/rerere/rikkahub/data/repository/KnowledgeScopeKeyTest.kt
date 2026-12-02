package me.rerere.rikkahub.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class KnowledgeScopeKeyTest {
    @Test
    fun globalSourcesHaveAnExplicitStableScope() {
        assertEquals("", knowledgeScopeKey(null))
    }

    @Test
    fun workspaceSourcesRemainIsolatedByWorkspaceId() {
        assertEquals("workspace-a", knowledgeScopeKey("workspace-a"))
        assertEquals("workspace-b", knowledgeScopeKey("workspace-b"))
    }
}
