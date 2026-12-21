package me.rerere.rikkahub.data.ai.a2a

import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import java.security.MessageDigest

internal fun a2aToolName(agentUrl: String, skillId: String): String {
    val bytes = MessageDigest.getInstance("SHA-256")
        .digest("$agentUrl#$skillId".toByteArray(Charsets.UTF_8))
    val suffix = bytes.take(20).joinToString("") { "%02x".format(it) }
    return "a2a_$suffix"
}

internal fun createA2aTool(
    card: A2aAgentCard,
    skill: A2aSkill,
    client: A2aClient,
    headers: Map<String, String> = emptyMap(),
): Tool {
    val configuredClient = client.withHeaders(headers)
    card.validate()
    require(card.skills.any { it.id == skill.id }) { "Skill does not belong to Agent Card" }
    return Tool(
        name = a2aToolName(card.url, skill.id),
        description = skill.description.ifBlank { "Delegate a task to ${card.name}: ${skill.name}" },
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("message", buildJsonObject { put("type", JsonPrimitive("string")) })
                },
                required = listOf("message"),
            )
        },
        execute = { args ->
            val message = args.jsonObject["message"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("A2A message is required")
            val result = if (card.capabilities.streaming) {
                configuredClient.streamMessage(card, message).toList().joinToString("\n")
            } else {
                configuredClient.sendMessage(card.url, message)
            }
            listOf(UIMessagePart.Text(result))
        },
    )
}
