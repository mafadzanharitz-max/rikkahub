package me.rerere.ai.provider.providers.openai

import me.rerere.ai.provider.stream.SseEvent
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.ui.UIMessageAnnotation
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatCompletionsStreamDecoderNullTest {
    @Test
    fun `explicit null fields from compatible relays do not break decoding`() {
        val decoder = ChatCompletionsStreamDecoder()
        val lines = listOf(
            """
                {
                  "id": "r1",
                  "choices": [{
                    "index": 0,
                    "delta": {"content": null, "reasoning_content": "We"},
                    "finish_reason": null
                  }],
                  "usage": null
                }
            """.trimIndent(),
            "null",
            """
                {
                  "id": "r1",
                  "choices": [{
                    "index": 0,
                    "delta": {
                      "content": null,
                      "reasoning_content": " need",
                      "reasoning_details": [null]
                    },
                    "finish_reason": null
                  }],
                  "usage": null
                }
            """.trimIndent(),
            """
                {
                  "id": "r1",
                  "choices": [{
                    "index": 0,
                    "delta": {
                      "content": "Hi",
                      "annotations": [null, {"type": "url_citation", "url_citation": null}]
                    },
                    "finish_reason": null
                  }],
                  "usage": null
                }
            """.trimIndent(),
        )
        val chunks = lines.flatMap { decoder.accept(SseEvent(data = it)).chunks }

        assertEquals(
            "We need",
            chunks.filterIsInstance<StreamChunk.ReasoningDelta>().joinToString("") { it.text },
        )
        assertEquals("Hi", chunks.filterIsInstance<StreamChunk.TextDelta>().joinToString("") { it.text })
        assertEquals(0, chunks.filterIsInstance<StreamChunk.Annotations>().size)
    }

    @Test
    fun `unsupported and malformed annotations are ignored while valid citations retain offsets`() {
        val decoder = ChatCompletionsStreamDecoder()
        val payload = """
            {
              "id": "r2",
              "choices": [{
                "index": 0,
                "delta": {
                  "annotations": [
                    {"type": "future_annotation"},
                    {"type": "url_citation", "url_citation": null},
                    {
                      "type": "url_citation",
                      "url_citation": {
                        "title": "Docs",
                        "url": "https://example.com",
                        "start_index": 4,
                        "end_index": 9
                      }
                    }
                  ]
                },
                "finish_reason": null
              }]
            }
        """.trimIndent()

        val annotations = decoder.accept(SseEvent(data = payload)).chunks
            .filterIsInstance<StreamChunk.Annotations>()
            .flatMap { it.annotations }

        assertEquals(
            listOf(UIMessageAnnotation.UrlCitation(
                title = "Docs",
                url = "https://example.com",
                startIndex = 4,
                endIndex = 9,
            )),
            annotations,
        )
    }
}
