package me.rerere.rikkahub.ui.pages.assistant.detail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantPromptSyncTest {
    @Test
    fun syncsLoadedPromptWhenPlaceholderHasNotBeenEdited() {
        assertTrue(
            shouldSyncAssistantPromptDraft(
                currentDraft = "",
                previousAssistantPrompt = "",
            )
        )
    }

    @Test
    fun preservesUserDraftWhenAssistantPromptChanges() {
        assertFalse(
            shouldSyncAssistantPromptDraft(
                currentDraft = "user is editing",
                previousAssistantPrompt = "",
            )
        )
    }

    @Test
    fun allowsPromptSyncWhenAssistantIdChangesWithoutLocalEdits() {
        assertTrue(
            shouldSyncAssistantPromptDraft(
                currentDraft = "previous assistant prompt",
                previousAssistantPrompt = "previous assistant prompt",
            )
        )
    }
}
