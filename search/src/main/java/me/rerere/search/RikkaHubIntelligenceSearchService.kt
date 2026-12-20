package me.rerere.search

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.common.js.QuickJsFetchPolicy
import me.rerere.common.js.validateFetchUrl
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.net.URLEncoder
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.TimeUnit
import okio.Buffer

object RikkaHubIntelligenceSearchService : SearchService<SearchServiceOptions.RikkaHubIntelligenceOptions> {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    override val name = "RikkaHub Intelligence"
    private const val MAX_BYTES = 1_048_576L
    private const val MAX_TEXT = 12_000
    private val policy = QuickJsFetchPolicy(maxRequests = 24, maxResponseBytes = MAX_BYTES,
        maxRequestBodyBytes = 16_384, requireHttps = true, rejectPrivateAddresses = true)

    @Composable override fun Description() { Text(stringResource(R.string.rikka_intelligence_desc)) }

    override fun parameters(options: SearchServiceOptions.RikkaHubIntelligenceOptions): InputSchema = InputSchema.Obj(
        properties = buildJsonObject {
            put("query", buildJsonObject { put("type", "string"); put("description", SEARCH_QUERY_DESCRIPTION) })
            put("timeRange", buildJsonObject { put("type", "string"); put("enum", kotlinx.serialization.json.buildJsonArray {
                add(JsonPrimitive("any")); add(JsonPrimitive("day")); add(JsonPrimitive("week")); add(JsonPrimitive("month")) }) })
            put("includeDomains", buildJsonObject { put("type", "array"); put("items", buildJsonObject { put("type", "string") }) })
            put("excludeDomains", buildJsonObject { put("type", "array"); put("items", buildJsonObject { put("type", "string") }) })
        }, required = listOf("query"))

    override fun scrapingParameters(options: SearchServiceOptions.RikkaHubIntelligenceOptions): InputSchema = InputSchema.Obj(
        properties = buildJsonObject { put("urls", buildJsonObject { put("type", "array"); put("maxItems", 5); put("items", buildJsonObject { put("type", "string") }) }) },
        required = listOf("urls"))

    override suspend fun search(params: JsonObject, commonOptions: SearchCommonOptions, serviceOptions: SearchServiceOptions.RikkaHubIntelligenceOptions): Result<SearchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val query = params["query"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }?.take(512) ?: error("query is required")
            val range = params["timeRange"]?.jsonPrimitive?.content ?: serviceOptions.defaultTimeRange
            require(range in setOf("any", "day", "week", "month"))
            val include = domainList(params, "includeDomains").ifEmpty { serviceOptions.includeDomains }
            val exclude = domainList(params, "excludeDomains").ifEmpty { serviceOptions.excludeDomains }
            val result = when {
                serviceOptions.tavilyApiKey.isNotBlank() -> searchTavily(query, commonOptions.resultSize, serviceOptions.tavilyApiKey)
                serviceOptions.exaApiKey.isNotBlank() -> searchExa(query, commonOptions.resultSize, serviceOptions.exaApiKey)
                else -> searchFree(query, commonOptions.resultSize, serviceOptions.preferIndonesianLocale)
            }
            val filtered = filterResults(result.items, range, include, exclude)
            val finalItems = if (serviceOptions.autoScrapeTopResults) {
                val scraped = scrapeUrls(filtered.take(3).map { it.url }, serviceOptions).urls.associateBy { it.url }
                filtered.map { item -> scraped[item.url]?.let { item.copy(text = it.content) } ?: item }
            } else filtered
            result.copy(items = finalItems.take(commonOptions.resultSize.coerceIn(1, 20)), retrievedAt = Instant.now().toString())
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun scrape(params: JsonObject, commonOptions: SearchCommonOptions, serviceOptions: SearchServiceOptions.RikkaHubIntelligenceOptions): Result<ScrapedResult> = withContext(Dispatchers.IO) {
        runCatching {
            val urls = params["urls"]?.jsonArray?.map { it.jsonPrimitive.content } ?: error("urls is required")
            require(urls.isNotEmpty() && urls.size <= 5)
            scrapeUrls(urls, serviceOptions)
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun domainList(params: JsonObject, key: String): List<String> = runCatching {
        params[key]?.jsonArray?.map { it.jsonPrimitive.content.lowercase(Locale.ROOT) }.orEmpty()
    }.getOrDefault(emptyList())

    internal fun filterResults(items: List<SearchResult.SearchResultItem>, range: String, include: List<String>, exclude: List<String>, now: Instant = Instant.now()): List<SearchResult.SearchResultItem> {
        require(range in setOf("any", "day", "week", "month"))
        val cutoff = when (range) { "day" -> now.minus(1, ChronoUnit.DAYS); "week" -> now.minus(7, ChronoUnit.DAYS); "month" -> now.minus(30, ChronoUnit.DAYS); else -> null }
        return items.filter { item ->
            val host = runCatching { java.net.URI(item.url).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return@filter false
            val included = include.isEmpty() || include.any { host == it || host.endsWith("." + it) }
            val blocked = exclude.any { host == it || host.endsWith("." + it) }
            val date = item.publishedDate?.let { runCatching { Instant.parse(it) }.getOrNull() }
            included && !blocked && (cutoff == null || date == null || !date.isBefore(cutoff))
        }
    }

    private suspend fun searchFree(query: String, limit: Int, indonesia: Boolean): SearchResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val region = if (indonesia) "&kl=id-id" else ""
        val items = mutableListOf<SearchResult.SearchResultItem>()
        runCatching {
            val doc = fetchDocument("https://html.duckduckgo.com/html/?q=" + encoded + region)
            doc.select(".result").forEach { node ->
                val link = node.selectFirst(".result__a") ?: return@forEach
                val url = link.absUrl("href").takeIf { it.startsWith("https://") } ?: return@forEach
                items += SearchResult.SearchResultItem(link.text(), url, node.selectFirst(".result__snippet")?.text().orEmpty())
            }
        }
        if (items.size < limit) runCatching {
            val lang = if (indonesia) "id" else "en"
            val doc = fetchDocument("https://www.bing.com/search?q=" + encoded + "&setlang=" + lang + "&cc=" + lang)
            doc.select("li.b_algo").forEach { node ->
                val link = node.selectFirst("h2 a") ?: return@forEach
                val url = link.absUrl("href").takeIf { it.startsWith("https://") } ?: return@forEach
                items += SearchResult.SearchResultItem(link.text(), url, node.selectFirst("p")?.text().orEmpty())
            }
        }
        runCatching {
            val lang = if (indonesia) "id" else "en"
            val data = json.parseToJsonElement(request("https://" + lang + ".wikipedia.org/w/api.php?action=query&list=search&srsearch=" + encoded + "&format=json&srlimit=5").body).jsonObject
            data["query"]?.jsonObject?.get("search")?.jsonArray.orEmpty().forEach { row ->
                val obj = row.jsonObject; val title = obj["title"]?.jsonPrimitive?.content ?: return@forEach
                val snippet = obj["snippet"]?.jsonPrimitive?.content.orEmpty().replace(Regex("<[^>]+>"), "")
                items += SearchResult.SearchResultItem(title, "https://" + lang + ".wikipedia.org/wiki/" + URLEncoder.encode(title.replace(" ", "_"), "UTF-8"), snippet)
            }
        }
        return SearchResult(items = items.distinctBy { it.url }.take(limit.coerceIn(1, 20)))
    }

    private suspend fun searchTavily(query: String, limit: Int, key: String): SearchResult {
        val body = """{"query":${json.encodeToString(query)},"max_results":${limit.coerceIn(1,20)},"search_depth":"advanced","include_answer":true}"""
        val response = request("https://api.tavily.com/search", body, mapOf("Authorization" to "Bearer " + key))
        check(response.code in 200..299) { "Tavily HTTP " + response.code }
        val data = json.parseToJsonElement(response.body).jsonObject
        val rows = data["results"]?.jsonArray.orEmpty().mapNotNull { row ->
            val obj = row.jsonObject; val url = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            SearchResult.SearchResultItem(obj["title"]?.jsonPrimitive?.content ?: url, url, obj["content"]?.jsonPrimitive?.content.orEmpty(), obj["published_date"]?.jsonPrimitive?.contentOrNull)
        }
        return SearchResult(answer = data["answer"]?.jsonPrimitive?.contentOrNull, items = rows)
    }

    private suspend fun searchExa(query: String, limit: Int, key: String): SearchResult {
        val body = """{"query":${SearchService.json.encodeToString(query)},"numResults":${limit.coerceIn(1,20)},"contents":{"text":true}}"""
        val response = request("https://api.exa.ai/search", body, mapOf("x-api-key" to key))
        check(response.code in 200..299) { "Exa HTTP " + response.code }
        val data = json.parseToJsonElement(response.body).jsonObject
        val rows = data["results"]?.jsonArray.orEmpty().mapNotNull { row ->
            val obj = row.jsonObject; val url = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            SearchResult.SearchResultItem(obj["title"]?.jsonPrimitive?.content ?: url, url, obj["text"]?.jsonPrimitive?.content.orEmpty(), obj["publishedDate"]?.jsonPrimitive?.contentOrNull)
        }
        return SearchResult(items = rows)
    }

    private data class Payload(val code: Int, val body: String)
    private suspend fun request(url: String, body: String? = null, headers: Map<String, String> = emptyMap()): Payload {
        val addresses = validateFetchUrl(url, policy)
        val parsed = url.toHttpUrlOrNull() ?: error("Invalid HTTPS URL")
        val client = SearchService.httpClient.newBuilder().dns(pinnedDns(parsed.host, addresses))
            .proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false).callTimeout(30, TimeUnit.SECONDS).build()
        val builder = Request.Builder().url(parsed).header("User-Agent", "RikkaHub-Intelligence/1.0").header("Accept", "text/html,application/json,*/*")
        headers.forEach { (name, value) -> builder.header(name, value) }
        if (body != null) builder.post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
        return client.newCall(builder.build()).execute().use { response ->
            val buffer = Buffer(); val source = response.body.source(); var remaining = MAX_BYTES + 1
            while (remaining > 0) { val count = source.read(buffer, minOf(8192L, remaining)); if (count == -1L) break; remaining -= count }
            require(buffer.size <= MAX_BYTES) { "Response exceeds 1 MiB" }
            Payload(response.code, buffer.readUtf8())
        }
    }

    private suspend fun fetchDocument(url: String): Document {
        val response = request(url); check(response.code in 200..299) { "HTTP " + response.code }
        return Jsoup.parse(response.body, url)
    }

    private suspend fun scrapeUrls(urls: List<String>, options: SearchServiceOptions.RikkaHubIntelligenceOptions): ScrapedResult {
        val rows = urls.map { url ->
            validateFetchUrl(url, policy)
            val doc = fetchDocument(url)
            val content = if (options.firecrawlApiKey.isNotBlank()) {
                val body = """{"url":${SearchService.json.encodeToString(url)},"formats":["markdown"]}"""
                val firecrawl = request("https://api.firecrawl.dev/v1/scrape", body, mapOf("Authorization" to "Bearer " + options.firecrawlApiKey))
                check(firecrawl.code in 200..299) { "Firecrawl HTTP " + firecrawl.code }
                val data = json.parseToJsonElement(firecrawl.body).jsonObject
                data["data"]?.jsonObject?.get("markdown")?.jsonPrimitive?.contentOrNull ?: doc.body().text()
            } else {
                val jinaHeaders = if (options.jinaApiKey.isNotBlank()) mapOf("Authorization" to "Bearer " + options.jinaApiKey) else emptyMap()
                val jina = runCatching { request("https://r.jina.ai/" + url, headers = jinaHeaders).also { check(it.code in 200..299) }.body }.getOrNull()
                jina?.takeIf { it.length > 80 && !it.startsWith("Error", true) } ?: cleanDocument(doc)
            }
            val image = (doc.selectFirst("meta[property=og:image]")?.attr("content")
                ?: doc.selectFirst("meta[name=twitter:image]")?.attr("content"))?.let { java.net.URI(url).resolve(it).toString() }
            ScrapedResultUrl(url, content.take(MAX_TEXT), ScrapedResultMetadata(
                title = doc.title().takeIf { it.isNotBlank() },
                description = doc.selectFirst("meta[name=description]")?.attr("content")?.takeIf { it.isNotBlank() },
                language = doc.selectFirst("html")?.attr("lang")?.takeIf { it.isNotBlank() },
                imageUrl = image
            ))
        }
        return ScrapedResult(rows, Instant.now().toString())
    }

    internal fun pinnedDns(host: String, addresses: List<InetAddress>): Dns {
        require(addresses.isNotEmpty())
        return Dns { requested ->
            if (!requested.equals(host, true)) throw UnknownHostException("Unvalidated hostname")
            addresses
        }
    }

    internal fun parseHtmlFallback(url: String, html: String): ScrapedResultUrl {
        val doc = Jsoup.parse(html, url)
        doc.select("script,style,noscript,svg,nav,footer,header,form,iframe").remove()
        val image = (doc.selectFirst("meta[property=og:image]")?.attr("content")
            ?: doc.selectFirst("meta[name=twitter:image]")?.attr("content"))
            ?.let { java.net.URI(url).resolve(it).toString() }
        return ScrapedResultUrl(url, doc.body()?.text().orEmpty().take(MAX_TEXT), ScrapedResultMetadata(
            title = doc.title().takeIf { it.isNotBlank() },
            description = doc.selectFirst("meta[name=description]")?.attr("content")?.takeIf { it.isNotBlank() },
            language = doc.selectFirst("html")?.attr("lang")?.takeIf { it.isNotBlank() },
            imageUrl = image
        ))
    }

    private fun cleanDocument(doc: Document): String {
        doc.select("script,style,noscript,svg,nav,footer,header,form,iframe").remove()
        return doc.body()?.text().orEmpty().take(MAX_TEXT)
    }
}