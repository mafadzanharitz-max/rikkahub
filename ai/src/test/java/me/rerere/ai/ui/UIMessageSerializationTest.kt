package me.rerere.ai.ui

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class UIMessageSerializationTest {

    @Test
    fun `URL citations survive message serialization`() {
        val citation = UIMessageAnnotation.UrlCitation(
            title = "Official documentation",
            url = "https://example.com/docs",
        )
        val message = UIMessage.assistant("See the source.").copy(
            annotations = listOf(citation),
        )

        val decoded = Json.decodeFromString<UIMessage>(Json.encodeToString(message))

        assertEquals(listOf(citation), decoded.annotations)
    }

    @Test
    fun `URL citation offsets survive message serialization`() {
        val citation = UIMessageAnnotation.UrlCitation(
            title = "Docs",
            url = "https://example.com",
            startIndex = 3,
            endIndex = 12,
        )
        val message = UIMessage.assistant("See docs").copy(annotations = listOf(citation))

        val decoded = Json.decodeFromString<UIMessage>(Json.encodeToString(message))

        assertEquals(listOf(citation), decoded.annotations)
    }

    @Test
    fun `citation source identity and text segment offsets survive serialization`() {
        val text = UIMessagePart.Text(
            text = "docs",
            sourcePartId = "msg_1:text:0",
            sourceTextStartIndex = 5,
        )
        val citation = UIMessageAnnotation.UrlCitation(
            title = "Docs",
            url = "https://example.com",
            startIndex = 5,
            endIndex = 9,
            sourcePartId = "msg_1:text:0",
        )
        val message = UIMessage.assistant("").copy(
            parts = listOf(text),
            annotations = listOf(citation),
        )

        val decoded = Json.decodeFromString<UIMessage>(Json.encodeToString(message))

        assertEquals(text, decoded.parts.single())
        assertEquals(citation, decoded.annotations.single())
    }

    @Test
    fun `legacy text parts decode without source identity`() {
        val legacy = """{"role":"assistant","parts":[{"type":"text","text":"old"}]}"""

        val text = Json.decodeFromString<UIMessage>(legacy)
            .parts.single() as UIMessagePart.Text

        assertNull(text.sourcePartId)
        assertNull(text.sourceTextStartIndex)
    }

    @Test
    fun `legacy URL citations without offsets remain readable`() {
        val legacy = """
            {
              "role": "assistant",
              "parts": [],
              "annotations": [
                {
                  "type": "url_citation",
                  "title": "Docs",
                  "url": "https://example.com"
                }
              ]
            }
        """.trimIndent()

        val citation = Json.decodeFromString<UIMessage>(legacy).annotations.single()
            as UIMessageAnnotation.UrlCitation

        assertEquals("Docs", citation.title)
        assertEquals("https://example.com", citation.url)
        assertNull(citation.startIndex)
        assertNull(citation.endIndex)
        assertNull(citation.sourcePartId)
    }

    @Test
    fun `messages stored before annotations existed decode without citations`() {
        val legacy = """{"id":"00000000-0000-0000-0000-000000000001","role":"assistant","parts":[]}"""

        assertTrue(Json.decodeFromString<UIMessage>(legacy).annotations.isEmpty())
    }

    @Test
    fun `synthetic marker is not serialized`() {
        val message = UIMessage.user("internal").copy(isSynthetic = true)

        val encoded = Json.encodeToString(message)
        val decoded = Json.decodeFromString<UIMessage>(encoded)

        assertTrue(message.isSynthetic)
        assertFalse(encoded.contains("isSynthetic"))
        assertFalse(decoded.isSynthetic)
    }

    @Test
    fun `context checkpoint marker survives serialization`() {
        val message = UIMessage.user("summary").copy(isContextCheckpoint = true)

        val decoded = Json.decodeFromString<UIMessage>(Json.encodeToString(message))

        assertTrue(decoded.isContextCheckpoint)
    }

    @Test
    fun `messages stored before checkpoints existed decode as ordinary messages`() {
        val legacy = """{"id":"00000000-0000-0000-0000-000000000001","role":"user","parts":[]}"""

        assertFalse(Json.decodeFromString<UIMessage>(legacy).isContextCheckpoint)
    }

    @Test
    fun `model snapshot survives serialization`() {
        val modelId = Uuid.random()
        val message = UIMessage.assistant("hi").copy(
            modelId = modelId,
            modelSnapshot = ModelSnapshot(modelId = "gpt-test", displayName = "GPT Test"),
        )

        val shown = Json.decodeFromString<UIMessage>(Json.encodeToString(message)).snapshotModel()

        assertEquals(modelId, shown?.id)
        assertEquals("gpt-test", shown?.modelId)
        assertEquals("GPT Test", shown?.displayName)
    }

    @Test
    fun `messages stored before model snapshots existed decode without one`() {
        val legacy = """{"role":"assistant","parts":[],"modelId":"00000000-0000-0000-0000-000000000001"}"""

        assertNull(Json.decodeFromString<UIMessage>(legacy).snapshotModel())
    }
}
