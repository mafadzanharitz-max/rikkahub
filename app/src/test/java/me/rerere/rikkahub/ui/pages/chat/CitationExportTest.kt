package me.rerere.rikkahub.ui.pages.chat

import me.rerere.ai.ui.UIMessageAnnotation
import org.junit.Assert.assertEquals
import org.junit.Test

class CitationExportTest {

    @Test
    fun `markdown export preserves citation titles and URLs`() {
        val citations = listOf(
            UIMessageAnnotation.UrlCitation(
                title = "Official [API] docs",
                url = "https://example.com/a(b)?q=hello world",
            ),
        )

        assertEquals(
            "\n\n**Sources**\n- [Official \\[API\\] docs](<https://example.com/a(b)?q=hello%20world>)\n",
            formatCitationMarkdown(citations),
        )
    }

    @Test
    fun `markdown export omits empty citation section`() {
        assertEquals("", formatCitationMarkdown(emptyList()))
    }
}
