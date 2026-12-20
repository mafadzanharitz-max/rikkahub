package me.rerere.search

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException
import java.time.Instant

class RikkaHubIntelligenceSearchServiceTest {
    @Test
    fun `options serialize BYOK and preferences`() {
        val options = SearchServiceOptions.RikkaHubIntelligenceOptions(autoScrapeTopResults = true, defaultTimeRange = "week",
            includeDomains = listOf("example.id"), jinaApiKey = "j", tavilyApiKey = "t", exaApiKey = "e", firecrawlApiKey = "f")
        val decoded = SearchService.json.decodeFromString<SearchServiceOptions>(SearchService.json.encodeToString<SearchServiceOptions>(options))
            as SearchServiceOptions.RikkaHubIntelligenceOptions
        assertEquals(options, decoded)
    }

    @Test
    fun `domain filters allow subdomains and reject excluded hosts`() {
        val rows = listOf(SearchResult.SearchResultItem("allowed", "https://news.example.id/a", ""),
            SearchResult.SearchResultItem("blocked", "https://blocked.test/b", ""),
            SearchResult.SearchResultItem("other", "https://other.test/c", ""))
        assertEquals(listOf("allowed"), RikkaHubIntelligenceSearchService.filterResults(rows, "any",
            listOf("example.id"), listOf("blocked.test")).map { it.title })
    }

    @Test
    fun `week range removes old dated sources and retains undated sources`() {
        val now = Instant.parse("2026-12-20T00:00:00Z")
        val rows = listOf(SearchResult.SearchResultItem("fresh", "https://fresh.test", "", "2026-12-19T00:00:00Z"),
            SearchResult.SearchResultItem("stale", "https://stale.test", "", "2026-11-01T00:00:00Z"),
            SearchResult.SearchResultItem("unknown", "https://unknown.test", ""))
        assertEquals(listOf("fresh", "unknown"), RikkaHubIntelligenceSearchService.filterResults(rows, "week",
            emptyList(), emptyList(), now).map { it.title })
    }

    @Test
    fun `Jsoup fallback extracts readable text and og image metadata`() {
        val html = """<html lang="id"><head><title>Artikel</title><meta name="description" content="Deskripsi"><meta property="og:image" content="/cover.png"></head><body><nav>Menu</nav><main><p>Isi artikel penting.</p></main><script>secret()</script></body></html>"""
        val result = RikkaHubIntelligenceSearchService.parseHtmlFallback("https://example.test/news/1", html)
        assertEquals("Artikel", result.metadata?.title)
        assertEquals("https://example.test/cover.png", result.metadata?.imageUrl)
        assertEquals("Isi artikel penting.", result.content)
    }

    @Test
    fun `DNS resolver pins validated addresses and rejects other hosts`() {
        val address = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))
        val dns = RikkaHubIntelligenceSearchService.pinnedDns("example.test", listOf(address))
        assertEquals(listOf(address), dns.lookup("example.test"))
        assertThrows(UnknownHostException::class.java) { dns.lookup("attacker.test") }
    }
}
