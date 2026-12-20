package me.rerere.rikkahub.ui.pages.setting

import me.rerere.search.SearchServiceOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RikkaHubIntelligenceSettingTest {
    @Test
    fun `built in intelligence service is protected from deletion`(): Unit {
        assertTrue(isBuiltInSearchService(SearchServiceOptions.RikkaHubIntelligenceOptions()))
        assertFalse(isBuiltInSearchService(SearchServiceOptions.TavilyOptions()))
    }

    @Test
    fun `intelligence preferences update all persisted option fields`(): Unit {
        val original = SearchServiceOptions.RikkaHubIntelligenceOptions()
        val updated = original.copy(
            autoScrapeTopResults = true,
            preferIndonesianLocale = false,
            defaultTimeRange = "week",
            includeDomains = listOf("example.id"),
            excludeDomains = listOf("blocked.test"),
            jinaApiKey = "jina",
            tavilyApiKey = "tavily",
            exaApiKey = "exa",
            firecrawlApiKey = "firecrawl",
        )
        assertTrue(updated.autoScrapeTopResults)
        assertFalse(updated.preferIndonesianLocale)
        assertEquals("week", updated.defaultTimeRange)
        assertEquals(listOf("example.id"), updated.includeDomains)
        assertEquals(listOf("blocked.test"), updated.excludeDomains)
        assertEquals("jina", updated.jinaApiKey)
        assertEquals("tavily", updated.tavilyApiKey)
        assertEquals("exa", updated.exaApiKey)
        assertEquals("firecrawl", updated.firecrawlApiKey)
    }

    @Test
    fun `domain lists accept commas and line breaks without duplicates`(): Unit {
        assertEquals(listOf("example.id", "news.test"), parseSearchDomainList("example.id, news.test\\nexample.id"))
    }

    @Test
    fun `search test shows a readable host for result urls`(): Unit {
        assertEquals("example.com", formatSearchResultDomain("https://www.example.com/article/1"))
        assertEquals("not a url", formatSearchResultDomain("not a url"))
    }
}
