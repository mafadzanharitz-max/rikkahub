package me.rerere.rikkahub.ui.pages.setting

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServerNameValidationTest {
    @Test
    fun acceptsNamesWithSupportedCharacters() {
        assertTrue(isValidMcpName("Exa Search"))
        assertTrue(isValidMcpName("Parallel.ai"))
        assertTrue(isValidMcpName("My_Server-01"))
        assertTrue(isValidMcpName("  Exa Search  "))
    }

    @Test
    fun rejectsBlankNamesAndUnsupportedCharacters() {
        assertFalse(isValidMcpName(""))
        assertFalse(isValidMcpName("   "))
        assertFalse(isValidMcpName("Server@123"))
    }
}
