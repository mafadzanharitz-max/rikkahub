package me.rerere.rikkahub.ui.components.message

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.rikkahub.utils.JsonInstant
import java.net.URI

/**
 * Resolve a short citation ID from an executed search_web tool output and open only
 * absolute HTTP(S) URLs. Malformed outputs and unsupported URL schemes are ignored.
 */
internal fun openSearchCitation(
    toolOutputs: Iterable<String>,
    citationId: String,
    openUrl: (String) -> Unit,
): Boolean {
    if (citationId.length != 6) return false
    for (outputText in toolOutputs) {
        val items = runCatching {
            JsonInstant.parseToJsonElement(outputText).jsonObject["items"]?.jsonArray
        }.getOrNull() ?: continue
        for (item in items) {
            val itemId = runCatching { item.jsonObject["id"]?.jsonPrimitive?.content }.getOrNull() ?: continue
            if (itemId != citationId) continue
            val url = runCatching { item.jsonObject["url"]?.jsonPrimitive?.content }.getOrNull() ?: continue
            if (!url.isSafeSearchCitationUrl()) return false
            openUrl(url)
            return true
        }
    }
    return false
}

private fun String.isSafeSearchCitationUrl(): Boolean = runCatching {
    val uri = URI(this)
    (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) &&
        !uri.host.isNullOrBlank() &&
        uri.rawUserInfo == null
}.getOrDefault(false)
