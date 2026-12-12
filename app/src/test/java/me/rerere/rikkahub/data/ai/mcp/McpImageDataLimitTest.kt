package me.rerere.rikkahub.data.ai.mcp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class McpImageDataLimitTest {
    @Test
    fun decodesSmallBase64ImageData() {
        assertArrayEquals(byteArrayOf(1, 2, 3), decodeMcpImageData("AQID"))
    }

    @Test
    fun acceptsEncodedLengthAtConfiguredLimit() {
        requireMcpImageDataWithinLimit(MAX_MCP_IMAGE_BASE64_CHARS)
    }

    @Test
    fun rejectsEncodedLengthAboveConfiguredLimitBeforeDecoding() {
        assertThrows(IllegalArgumentException::class.java) {
            requireMcpImageDataWithinLimit(MAX_MCP_IMAGE_BASE64_CHARS + 1)
        }
    }

    @Test
    fun rejectsNegativeEncodedLength() {
        // Defensive contract for callers that provide a computed length.
        assertThrows(IllegalArgumentException::class.java) {
            requireMcpImageDataWithinLimit(-1)
        }
    }
}
