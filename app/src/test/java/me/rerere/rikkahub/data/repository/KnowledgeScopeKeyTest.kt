package me.rerere.rikkahub.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun chatSourcesUseConversationSpecificScopes() {
        assertEquals("conversation:chat-a", knowledgeConversationScopeKey("chat-a"))
        assertEquals("conversation:chat-b", knowledgeConversationScopeKey("chat-b"))
    }

    @Test
    fun retrievalIncludesWorkspaceAndCurrentConversationButNotOtherChats() {
        assertEquals(
            "workspace-a" to "conversation:chat-a",
            knowledgeSearchScopeKeys("workspace-a", "chat-a"),
        )
        assertEquals("" to "conversation:chat-a", knowledgeSearchScopeKeys(null, "chat-a"))
    }

    @Test
    fun chatScopeCannotBeUsedAsGlobalOrWorkspaceScope() {
        assertTrue(canSaveConversationKnowledge(null, "conversation:chat-a", "chat-a"))
        assertFalse(canSaveConversationKnowledge("workspace-a", "conversation:chat-a", "chat-a"))
        assertFalse(canSaveConversationKnowledge(null, "conversation:chat-b", "chat-a"))
    }
}
