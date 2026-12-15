package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.mcp.McpTool
import java.security.MessageDigest
import kotlin.uuid.Uuid

/**
 * Stable provider-safe tool identifier. The full server UUID scopes the tool across servers;
 * a SHA-256 suffix preserves uniqueness for long or non-ASCII remote tool names.
 * The result is <= 57 ASCII characters and starts with a letter.
 */
internal fun mcpToolIdentifier(serverId: Uuid, remoteToolName: String): String {
    val serverToken = serverId.toString().replace("-", "")
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(remoteToolName.toByteArray(Charsets.UTF_8))
    val toolToken = digest.take(10).joinToString("") { byte -> "%02x".format(byte) }
    return "mcp_${serverToken}_${toolToken}"
}

/**
 * Registers a uniquely named MCP tool while retaining its old display-name key as a
 * lookup-only alias for persisted, in-flight conversations. Aliases are never sent to providers.
 */
internal fun createMcpToolDefinition(
    serverId: Uuid,
    serverName: String,
    tool: McpTool,
    callTool: suspend (Uuid, String, JsonObject, Boolean) -> List<UIMessagePart>,
): Tool {
    val legacyName = "mcp__${serverName}__${tool.name}"
    return Tool(
        name = mcpToolIdentifier(serverId, tool.name),
        description = tool.description ?: "",
        parameters = { tool.inputSchema },
        needsApproval = { tool.needsApproval },
        execute = { callTool(serverId, tool.name, it.jsonObject, false) },
        executeWithApproval = { args, approved ->
            callTool(serverId, tool.name, args.jsonObject, approved)
        },
        aliases = setOf(legacyName),
    )
}
