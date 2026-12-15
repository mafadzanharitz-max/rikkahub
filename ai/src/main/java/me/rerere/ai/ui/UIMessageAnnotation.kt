package me.rerere.ai.ui

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed class UIMessageAnnotation {
    @Serializable
    @SerialName("url_citation")
    data class UrlCitation(
        val title: String,
        val url: String,
        val startIndex: Int? = null,
        val endIndex: Int? = null,
        val sourcePartId: String? = null,
    ) : UIMessageAnnotation()
}
