package me.rerere.ai.provider

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart

/**
 * Validates the modalities that remain in the final, transformed request.
 * Model metadata and adapter serialization support are independent requirements.
 */
fun validateInputModalities(
    messages: List<UIMessage>,
    model: Model,
    adapterInputModalities: Set<Modality>,
) {
    val used = buildSet {
        messages.forEach { message ->
            message.parts.forEach { part ->
                when {
                    message.role == MessageRole.USER || message.role == MessageRole.TOOL ->
                        addAll(part.inputModalitiesRecursively())
                    part is UIMessagePart.Tool -> addAll(part.inputModalitiesRecursively())
                }
            }
        }
    }
    val unsupportedByModel = used - model.inputModalities.toSet()
    require(unsupportedByModel.isEmpty()) {
        "Model '" + model.modelId + "' does not declare support for input modalities: " +
            unsupportedByModel.joinToString { it.name.lowercase() }
    }
    val unsupportedByAdapter = used - adapterInputModalities
    require(unsupportedByAdapter.isEmpty()) {
        "Provider adapter does not support input modalities: " +
            unsupportedByAdapter.joinToString { it.name.lowercase() }
    }
}

private fun UIMessagePart.inputModalitiesRecursively(): Set<Modality> = when (this) {
    is UIMessagePart.Text, is UIMessagePart.Notice -> setOf(Modality.TEXT)
    is UIMessagePart.Image -> setOf(Modality.IMAGE)
    is UIMessagePart.Video -> setOf(Modality.VIDEO)
    is UIMessagePart.Audio -> setOf(Modality.AUDIO)
    is UIMessagePart.Tool -> output.flatMapTo(mutableSetOf()) { it.inputModalitiesRecursively() }
    else -> emptySet()
}
