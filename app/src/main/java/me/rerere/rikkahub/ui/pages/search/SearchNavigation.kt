package me.rerere.rikkahub.ui.pages.search

import me.rerere.rikkahub.data.db.fts.MessageSearchResult
import kotlin.uuid.Uuid

internal data class SearchNavigationTarget(
    val conversationId: Uuid,
    val nodeId: Uuid,
)

internal fun searchNavigationTarget(result: MessageSearchResult): SearchNavigationTarget? = runCatching {
    SearchNavigationTarget(
        conversationId = Uuid.parse(result.conversationId),
        nodeId = Uuid.parse(result.nodeId),
    )
}.getOrNull()
