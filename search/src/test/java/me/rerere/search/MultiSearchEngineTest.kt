package me.rerere.search

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSearchEngineTest {
    private val first = SearchServiceOptions.BingLocalOptions()
    private val second = SearchServiceOptions.SearXNGOptions(url = "https://search.example")

    @Test
    fun `merges duplicate URLs and records all contributing sources`() = runBlocking {
        val result = MultiSearchEngine.search(
            params = buildJsonObject {},
            commonOptions = SearchCommonOptions(resultSize = 10),
            providers = listOf(first, second),
        ) { provider, _, _ ->
            if (provider.id == first.id) {
                Result.success(
                    SearchResult(
                        items = listOf(
                            SearchResult.SearchResultItem(
                                title = "First title",
                                url = "https://example.com/story?utm_source=one#top",
                                text = "short",
                            ),
                            SearchResult.SearchResultItem(
                                title = "Second",
                                url = "https://example.com/other",
                                text = "other",
                            ),
                        )
                    )
                )
            } else {
                Result.success(
                    SearchResult(
                        items = listOf(
                            SearchResult.SearchResultItem(
                                title = "Duplicate title",
                                url = "https://example.com/story",
                                text = "a longer description from the second provider",
                                highlights = listOf("highlight"),
                            )
                        )
                    )
                )
            }
        }.getOrThrow()

        assertEquals(2, result.items.size)
        val merged = result.items.first { it.url.contains("/story") }
        assertEquals(2, merged.sources.size)
        assertEquals("a longer description from the second provider", merged.text)
        assertEquals(listOf("highlight"), merged.highlights)
    }

    @Test
    fun `keeps successful results when one provider fails`() = runBlocking {
        val result = MultiSearchEngine.search(
            params = buildJsonObject {},
            commonOptions = SearchCommonOptions(),
            providers = listOf(first, second),
        ) { provider, _, _ ->
            if (provider.id == first.id) {
                Result.success(
                    SearchResult(
                        items = listOf(
                            SearchResult.SearchResultItem("Working", "https://example.com/ok", "snippet")
                        )
                    )
                )
            } else {
                Result.failure(IllegalStateException("provider unavailable"))
            }
        }.getOrThrow()

        assertEquals(1, result.items.size)
        assertEquals("Working", result.items.single().title)
    }

    @Test
    fun `fails clearly when every selected provider fails`() = runBlocking {
        val result = MultiSearchEngine.search(
            params = buildJsonObject {},
            commonOptions = SearchCommonOptions(),
            providers = listOf(first, second),
        ) { _, _, _ -> Result.failure(IllegalStateException("offline")) }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("All 2 selected"))
    }

    @Test
    fun `requires at least two distinct providers`() = runBlocking {
        val result = MultiSearchEngine.search(
            params = buildJsonObject {},
            commonOptions = SearchCommonOptions(),
            providers = listOf(first, first),
        ) { _, _, _ -> Result.success(SearchResult(items = emptyList())) }

        assertTrue(result.isFailure)
    }
}
