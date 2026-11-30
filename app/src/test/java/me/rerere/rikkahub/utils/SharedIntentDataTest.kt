package me.rerere.rikkahub.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedIntentDataTest {
    @Test
    fun acceptsStringAndRichTextPayloads() {
        assertEquals("plain text", SharedIntentData.text("plain text"))
        assertEquals("rich text", SharedIntentData.text(StringBuilder("rich text")))
    }

    @Test
    fun rejectsUnexpectedTextPayloadTypes() {
        assertNull(SharedIntentData.text(42))
        assertNull(SharedIntentData.text(Any()))
    }

    @Test
    fun acceptsContentAndLegacyFileUris() {
        assertEquals(
            "content://example.provider/images/1",
            SharedIntentData.streamUri("content://example.provider/images/1")
        )
        assertEquals(
            "file:///sdcard/Pictures/image.jpg",
            SharedIntentData.streamUri("file:///sdcard/Pictures/image.jpg")
        )
    }

    @Test
    fun rejectsUnsupportedMalformedAndRelativeUris() {
        assertNull(SharedIntentData.streamUri("https://example.com/image.jpg"))
        assertNull(SharedIntentData.streamUri("content:/missing-authority"))
        assertNull(SharedIntentData.streamUri("relative/image.jpg"))
        assertNull(SharedIntentData.streamUri("not a uri"))
        assertNull(SharedIntentData.streamUri(Any()))
    }
}
