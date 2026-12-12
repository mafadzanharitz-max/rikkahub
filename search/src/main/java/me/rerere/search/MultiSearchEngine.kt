package me.rerere.search

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Runs only explicitly selected providers. Provider calls are bounded to avoid
 * unbounded network fan-out on low-memory devices; failed providers do not discard
 * successful results.
 */
object MultiSearchEngine {
    private const val MAX_CONCURRENT_PROVIDERS = 3
    private const val RRF_K = 60.0

    suspend fun search(
        params: JsonObject,
        commonOptions: SearchCommonOptions,
        providers: List<SearchServiceOptions>,
        searcher: suspend (
            SearchServiceOptions,
            JsonObject,
            SearchCommonOptions,
        ) -> Result<SearchResult> = { options, queryParams, common ->
            SearchService.getService(options).search(queryParams, common, options)
        },
    ): Result<SearchResult> {
        val selected = providers.distinctBy { it.id }
        if (selected.size < 2) {
            return Result.failure(IllegalArgumentException("Multi-source search requires at least two selected providers"))
        }

        return try {
            val semaphore = Semaphore(MAX_CONCURRENT_PROVIDERS)
            supervisorScope {
                val outcomes = selected.map { provider ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            try {
                                searcher(provider, params, commonOptions)
                                    .map { provider.displayName to it }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                Result.failure(failure)
                            }
                        }
                    }
                }.awaitAll()

                val successful = outcomes.mapNotNull { it.getOrNull() }
                if (successful.isEmpty()) {
                    Result.failure(
                        IllegalStateException("All ${selected.size} selected search providers failed")
                    )
                } else {
                    Result.success(merge(successful, commonOptions.resultSize))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    internal fun merge(
        providerResults: List<Pair<String, SearchResult>>,
        resultSize: Int,
    ): SearchResult {
        data class Aggregate(
            var item: SearchResult.SearchResultItem,
            var score: Double,
            val sources: LinkedHashSet<String>,
            val highlights: LinkedHashSet<String>,
            val firstSeen: Int,
        )

        val merged = LinkedHashMap<String, Aggregate>()
        var sequence = 0

        providerResults.forEach { (providerName, result) ->
            result.items.forEachIndexed { rank, item ->
                val key = canonicalUrl(item.url) ?: return@forEachIndexed
                val contribution = 1.0 / (RRF_K + rank + 1.0)
                val current = merged[key]
                if (current == null) {
                    merged[key] = Aggregate(
                        item = item.copy(sources = listOf(providerName)),
                        score = contribution,
                        sources = linkedSetOf(providerName),
                        highlights = LinkedHashSet(item.highlights),
                        firstSeen = sequence++,
                    )
                } else {
                    current.score += contribution
                    current.sources += providerName
                    current.highlights += item.highlights
                    if (item.text.length > current.item.text.length) {
                        current.item = current.item.copy(text = item.text)
                    }
                    if (current.item.publishedDate == null && item.publishedDate != null) {
                        current.item = current.item.copy(publishedDate = item.publishedDate)
                    }
                }
            }
        }

        val items = merged.values
            .sortedWith(compareByDescending<Aggregate> { it.score }.thenBy { it.firstSeen })
            .take(resultSize.coerceIn(1, 50))
            .map { aggregate ->
                aggregate.item.copy(
                    sources = aggregate.sources.toList(),
                    highlights = aggregate.highlights.toList(),
                )
            }

        return SearchResult(
            answer = providerResults.firstNotNullOfOrNull { (_, result) ->
                result.answer?.takeIf { it.isNotBlank() }
            },
            items = items,
            images = providerResults.flatMap { it.second.images }.distinct(),
        )
    }

    private fun canonicalUrl(value: String): String? {
        val parsed = value.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http" && parsed.scheme != "https") return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null

        return parsed.newBuilder()
            .fragment(null)
            .apply {
                parsed.queryParameterNames
                    .filter { name ->
                        val normalized = name.lowercase()
                        normalized.startsWith("utm_") || normalized in TRACKING_PARAMETERS
                    }
                    .forEach { name -> removeAllQueryParameters(name) }
            }
            .build()
            .toString()
    }

    private val TRACKING_PARAMETERS = setOf(
        "fbclid",
        "gclid",
        "dclid",
        "mc_cid",
        "mc_eid",
        "ref_src",
        "igshid",
    )
}
