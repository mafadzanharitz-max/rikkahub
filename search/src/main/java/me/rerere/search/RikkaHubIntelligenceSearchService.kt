package me.rerere.search

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.common.js.QuickJsFetchPolicy
import me.rerere.common.js.validateFetchUrl
import me.rerere.search.SearchService.Companion.json

object RikkaHubIntelligenceSearchService : SearchService<SearchServiceOptions.RikkaHubIntelligenceOptions> {
    override val name: String = "RikkaHub Intelligence"

    private val fetchPolicy = QuickJsFetchPolicy(
        maxRequests = 24,
        maxResponseBytes = 1_048_576,
        maxRequestBodyBytes = 16_384,
        requireHttps = true,
        rejectPrivateAddresses = true,
    )

    @Composable
    override fun Description() {
        Text(stringResource(R.string.rikka_intelligence_desc))
    }

    override fun parameters(options: SearchServiceOptions.RikkaHubIntelligenceOptions): InputSchema =
        InputSchema.Obj(
            properties = buildJsonObject {
                put("query", buildJsonObject {
                    put("type", "string")
                    put("description", SEARCH_QUERY_DESCRIPTION)
                })
            },
            required = listOf("query"),
        )

    override fun scrapingParameters(options: SearchServiceOptions.RikkaHubIntelligenceOptions): InputSchema =
        InputSchema.Obj(
            properties = buildJsonObject {
                put("urls", buildJsonObject {
                    put("type", "array")
                    put("description", "Up to five public HTTPS URLs to extract")
                    put("items", buildJsonObject { put("type", "string") })
                    put("maxItems", 5)
                })
            },
            required = listOf("urls"),
        )

    override suspend fun search(
        params: JsonObject,
        commonOptions: SearchCommonOptions,
        serviceOptions: SearchServiceOptions.RikkaHubIntelligenceOptions,
    ): Result<SearchResult> = withContext(Dispatchers.IO) {
        runCatching<SearchResult> {
            val query = params["query"]?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }
                ?.take(512)
                ?: error("query is required")
            val script = loadScript("intelligence/search.js")
            val resultJson = CustomJsSearchService.executeScript(
                userScript = script,
                invocation = "search(${JsonPrimitive(query)}, ${commonOptions.resultSize.coerceIn(1, 20)})",
                fetchPolicy = fetchPolicy,
            )
            json.decodeFromString<SearchResult>(resultJson)
        }.onFailure { if (it is CancellationException) throw it }
    }

    override suspend fun scrape(
        params: JsonObject,
        commonOptions: SearchCommonOptions,
        serviceOptions: SearchServiceOptions.RikkaHubIntelligenceOptions,
    ): Result<ScrapedResult> = withContext(Dispatchers.IO) {
        runCatching<ScrapedResult> {
            val urls = params["urls"]?.jsonArray ?: error("urls is required")
            require(urls.isNotEmpty() && urls.size <= 5) { "Provide between one and five URLs" }
            val urlStrings = urls.map { it.jsonPrimitive.content }
            urlStrings.forEach { validateFetchUrl(it, fetchPolicy) }
            val script = loadScript("intelligence/scrape.js")
            val resultJson = CustomJsSearchService.executeScript(
                userScript = script,
                invocation = "scrape(${JsonArray(urlStrings.map(::JsonPrimitive))})",
                fetchPolicy = fetchPolicy,
            )
            json.decodeFromString<ScrapedResult>(resultJson)
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun loadScript(path: String): String {
        val context = SearchService.appContext ?: error("Application context is not initialized")
        return context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
