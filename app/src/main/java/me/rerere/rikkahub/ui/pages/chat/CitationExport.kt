package me.rerere.rikkahub.ui.pages.chat

import me.rerere.ai.ui.UIMessageAnnotation

internal fun formatCitationMarkdown(annotations: List<UIMessageAnnotation>): String {
    if (annotations.isEmpty()) return ""

    return buildString {
        append("\n\n**Sources**\n")
        annotations.forEach { annotation ->
            when (annotation) {
                is UIMessageAnnotation.UrlCitation -> {
                    val title = annotation.title
                        .replace("\\\\", "\\\\\\\\")
                        .replace("[", "\\\\[")
                        .replace("]", "\\\\]")
                        .replace("\n", " ")
                        .replace("\r", " ")
                    val url = annotation.url
                        .replace(" ", "%20")
                        .replace("\n", "%0A")
                        .replace("\r", "%0D")
                        .replace("<", "%3C")
                        .replace(">", "%3E")
                    append("- [$title](<$url>)\n")
                }
            }
        }
    }
}
