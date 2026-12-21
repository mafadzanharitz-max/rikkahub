package me.rerere.rikkahub.ui.pages.assistant

import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar

enum class AssistantBuiltInTemplateId {
    CUSTOM,
    TRANSLATOR,
    WRITER,
    RESEARCH,
}

data class AssistantBuiltInTemplate(
    val id: AssistantBuiltInTemplateId,
    val name: String,
    val avatarEmoji: String,
    val systemPrompt: String,
    val description: String,
)

fun createAssistantFromTemplate(template: AssistantBuiltInTemplate): Assistant =
    if (template.id == AssistantBuiltInTemplateId.CUSTOM) {
        Assistant()
    } else {
        Assistant(
            name = template.name,
            avatar = template.avatarEmoji.takeIf { it.isNotBlank() }
                ?.let { Avatar.Emoji(it) } ?: Avatar.Dummy,
            systemPrompt = template.systemPrompt,
        )
    }
