package me.rerere.rikkahub.data.ai.tools.local

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardToolTest {
    @Test
    fun `clipboard write requires approval but read does not`() {
        assertTrue(clipboardWriteRequiresApproval("write"))
        assertFalse(clipboardWriteRequiresApproval("read"))
    }

    @Test
    fun `clipboard write is rejected without approval`() {
        val error = runCatching { requireClipboardWriteApproval("write", approved = false) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
    }

    @Test
    fun `clipboard write proceeds only with approval`() {
        requireClipboardWriteApproval("write", approved = true)
        requireClipboardWriteApproval("read", approved = false)
    }
}
