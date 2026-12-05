package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import me.rerere.ai.core.Tool
import me.rerere.ai.core.InputSchema
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.utils.JsonInstantPretty
import me.rerere.rikkahub.utils.toLocalString
import me.rerere.search.MultiSearchEngine
import me.rerere.search.SearchService
import me.rerere.search.SearchServiceOptions
import java.time.LocalDate
import kotlin.time.Clock
import kotlin.uuid.Uuid

fun createSearchTools(settings: Settings): Set<Tool> {
    return buildSet {
        add(
            Tool(
                name = "search_web",
                description = """
                    Search the web for up-to-date or specific information.
                    Use this when the user asks for the latest news, current facts, or needs verification.
                    Do not treat result order as proof of freshness. Prefer primary sources and inspect
                    each result's title, URL, publication date, and content before making a current claim.
                    Use the optional publication-date and domain filters only when they match the question.
                    If a date or primary source is missing, or sources conflict, run another focused search
                    or use scrape_web to verify the most relevant source before answering.
                    Generate focused keywords and run multiple searches if needed.
                    If multi-source search is enabled in settings, selected providers are queried concurrently;
                    results are deduplicated and ranked across sources. Provider usage fees may apply.
                    Today is ${LocalDate.now().toLocalString(true)}.

                    Response format:
                    - retrievedAt is the local retrieval time, never a publication date
                    - items[].id (short id), index, title, url, publishedDate (if supplied), highlights (if supplied), text
                    - images[]: image urls related to the query (may be empty)

                    Citations:
                    - After using results, add `[citation,domain](id)` after the sentence.
                    - Multiple citations are allowed.
                    - If no results are cited, omit citations.

                    Images:
                    - When images help the user understand the answer, embed relevant ones using Markdown: `![](url)`.
                    - Embed 2 to 4 images, and only use urls from `images[]` (never fabricate or alter urls).
                    - Usually place the images at the very beginning of your reply; skip them entirely if none are relevant.

                    Example:
                    The capital of France is Paris. [citation,example.com](abc123)
                    The population is about 2.1 million. [citation,example.com](abc123) [citation,example2.com](def456)
                    """.trimIndent(),
                parameters = {
                    val selectedOptions = settings.searchServices.getOrElse(
                        index = settings.searchServiceSelected,
                        defaultValue = { SearchServiceOptions.DEFAULT })
                    val multiOptions = settings.searchServices.filter { it.id in settings.searchMultiServiceIds }
                    val parameterOptions = if (settings.searchMultiEnabled && multiOptions.size >= 2) {
                        multiOptions.first()
                    } else {
                        selectedOptions
                    }
                    SearchService.getService(parameterOptions).parameters(parameterOptions)
                },
                execute = {
            
        add(
            Tool(
                name = "deep_research_web",
                description = """
                    Run a focused research pass using the configured search services, merge selected providers
                    when multi-source search is enabled, then scrape up to five top-ranked public sources when
                    the provider supports scraping. Returns source URLs and extracted content for evidence comparison.
                    This is a bounded single-pass research helper, not continuous monitoring or a guarantee of exhaustive coverage.
                """.trimIndent(),
                parameters = {
                    InputSchema.Obj(
                        properties = buildJsonObject {
                            put("query", buildJsonObject {
                                put("type", "string")
                                put("description", "Concise search keywords. Preserve proper nouns and technical terms; prefer the language used by authoritative sources.")
                            })
                        },
                        required = listOf("query"),
                    )
                },
                execute = {
                    val query = it.jsonObject["query"]?.jsonPrimitive?.content
                        ?.trim()?.takeIf { value -> value.isNotBlank() }?.take(512)
                        ?: error("query is required")
                    val selected = settings.searchServices.getOrElse(
                        settings.searchServiceSelected,
                        defaultValue = { SearchServiceOptions.DEFAULT },
                    )
                    val multi = settings.searchServices.filter { it.id in settings.searchMultiServiceIds }
                    val result = if (settings.searchMultiEnabled && multi.size >= 2) {
                        MultiSearchEngine.search(
                            params = JsonObject(mapOf("query" to JsonPrimitive(query))),
                            commonOptions = settings.searchCommonOptions,
                            providers = multi,
                        ).getOrThrow()
                    } else {
                        SearchService.getService(selected).search(
                            params = JsonObject(mapOf("query" to JsonPrimitive(query))),
                            commonOptions = settings.searchCommonOptions,
                            serviceOptions = selected,
                        ).getOrThrow()
                    }
                    val scrapeOption = (if (settings.searchMultiEnabled && multi.size >= 2) multi else listOf(selected))
                        .firstOrNull { option -> SearchService.getService(option).scrapingParameters(option) != null }
                    val urls = result.items.map { item -> item.url }.distinct().take(5)
                    val scraped = if (scrapeOption != null && urls.isNotEmpty()) {
                        val service = SearchService.getService(scrapeOption)
                        service.scrape(
                            params = JsonObject(mapOf("urls" to JsonArray(urls.map(::JsonPrimitive)))),
                            commonOptions = settings.searchCommonOptions,
                            serviceOptions = scrapeOption,
                        ).getOrNull()
                    } else null
                    val payload = JsonObject(
                        mapOf(
                            "query" to JsonPrimitive(query),
                            "search" to JsonInstantPretty.encodeToJsonElement(result),
                            "scrapedSources" to (scraped?.let { value -> JsonInstantPretty.encodeToJsonElement(value) } ?: JsonNull),
                        )
                    )
                    listOf(UIMessagePart.Text(payload.toString()))
                }
            )
        )

        val options = settings.searchServices.getOrElse(
                        index = settings.searchServiceSelected,
                        defaultValue = { SearchServiceOptions.DEFAULT })
                    val multiOptions = settings.searchServices.filter { it.id in settings.searchMultiServiceIds }
                    val searchResult = if (settings.searchMultiEnabled && multiOptions.size >= 2) {
                        MultiSearchEngine.search(
                            params = it.jsonObject,
                            commonOptions = settings.searchCommonOptions,
                            providers = multiOptions,
                        )
                    } else {
                        SearchService.getService(options).search(
                            params = it.jsonObject,
                            commonOptions = settings.searchCommonOptions,
                            serviceOptions = options,
                        )
                    }
                    val result = searchResult.getOrThrow().copy(retrievedAt = Clock.System.now().toString())
                    val results =
                        JsonInstantPretty.encodeToJsonElement(result).jsonObject.let { json ->
                            val map = json.toMutableMap()
                            map["items"] =
                                JsonArray(map["items"]!!.jsonArray.mapIndexed { index, item ->
                                    JsonObject(item.jsonObject.toMutableMap().apply {
                                        put("id", JsonPrimitive(Uuid.random().toString().take(6)))
                                        put("index", JsonPrimitive(index + 1))
                                    })
                                })
                            JsonObject(map)
                        }
                    listOf(UIMessagePart.Text(results.toString()))
                }
            )
        )

        val options = settings.searchServices.getOrElse(
            index = settings.searchServiceSelected,
            defaultValue = { SearchServiceOptions.DEFAULT })
        val service = SearchService.getService(options)
        if (service.scrapingParameters(options) != null) {
            add(
                Tool(
                    name = "scrape_web",
                    description = """
                        Scrape a URL for detailed page content.
                        Use this when the user requests content from a specific page, when search snippets are insufficient,
                        or when a current claim needs verification against a specific source.
                        Avoid using it for common questions unless the user asks.
                        """.trimIndent(),
                    parameters = {
                        val options = settings.searchServices.getOrElse(
                            index = settings.searchServiceSelected,
                            defaultValue = { SearchServiceOptions.DEFAULT })
                        val service = SearchService.getService(options)
                        service.scrapingParameters(options)
                    },
                    execute = {
                        val options = settings.searchServices.getOrElse(
                            index = settings.searchServiceSelected,
                            defaultValue = { SearchServiceOptions.DEFAULT })
                        val service = SearchService.getService(options)
                        val result = service.scrape(
                            params = it.jsonObject,
                            commonOptions = settings.searchCommonOptions,
                            serviceOptions = options,
                        ).getOrThrow().copy(retrievedAt = Clock.System.now().toString())
                        val payload = JsonInstantPretty.encodeToJsonElement(result).jsonObject
                        listOf(UIMessagePart.Text(payload.toString()))
                    }
                ))
        }
    }
}
