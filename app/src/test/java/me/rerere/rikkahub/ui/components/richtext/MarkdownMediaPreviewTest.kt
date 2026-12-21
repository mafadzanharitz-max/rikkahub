package me.rerere.rikkahub.ui.components.richtext

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownMediaPreviewTest {
    @Test
    fun standaloneSecureImageUrlsBecomeMarkdownImages(): Unit {
        val url = "https://example.com/photo.JPG?width=640&fit=cover"
        assertEquals("![rikkahub-direct-image]($url)", autoRenderDirectImageUrls(url))
    }

    @Test
    fun fencedAndInlineCodeRemainUnchanged(): Unit {
        val tick = "\u0060"
        val markdown = "~~~kotlin\nhttps://example.com/code.png\n~~~\n${tick}https://example.com/inline.jpg${tick}"
        assertEquals(markdown, autoRenderDirectImageUrls(markdown))
    }

    @Test
    fun nonHttpsAndNonImageUrlsRemainUnchanged(): Unit {
        val markdown = listOf("http://example.com/photo.jpg", "file:///storage/photo.png",
            "content://media/photo.webp", "https://example.com/page").joinToString("\n")
        assertEquals(markdown, autoRenderDirectImageUrls(markdown))
    }

    @Test
    fun onlyStandaloneImageUrlsAreConverted(): Unit {
        val tick = "\u0060"
        val markdown = "See https://example.com/photo.jpg and ${tick}https://example.com/code.png${tick}"
        assertEquals(markdown, autoRenderDirectImageUrls(markdown))
    }
}
