package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream

class UpdaterChecksumReaderTest {
    @Test
    fun readsChecksumWithinLimit() {
        val text = "0123456789abcdef  app.apk\n"
        assertEquals(
            text,
            UpdaterChecksumReader.read(ByteArrayInputStream(text.toByteArray()), text.length.toLong())
        )
    }

    @Test
    fun rejectsStreamThatExceedsLimitEvenWithoutContentLength() {
        try {
            UpdaterChecksumReader.read(ByteArrayInputStream(ByteArray(1025)), 1024L)
            fail("Expected checksum size limit to be enforced")
        } catch (_: IllegalArgumentException) {
            // Expected: the actual streamed byte count is bounded.
        }
    }

    @Test
    fun acceptsEmptyChecksumBodyAtReaderLayer() {
        assertEquals("", UpdaterChecksumReader.read(ByteArrayInputStream(ByteArray(0))))
    }
}
