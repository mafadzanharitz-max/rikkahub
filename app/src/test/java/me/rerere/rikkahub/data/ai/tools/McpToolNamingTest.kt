package me.rerere.rikkahub.data.ai.tools

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.mcp.McpTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class McpToolNamingTest {
    @Test
    fun `same remote tool name on different servers remains unique and dispatches to its owner`() = runTest {
        val firstServer = Uuid.random()
        val secondServer = Uuid.random()
        val dispatched = mutableListOf<Pair<Uuid, String>>()
        val callTool: suspend (Uuid, String, JsonObject, Boolean) -> List<UIMessagePart> =
            { serverId, toolName, _, _ ->
                dispatched += serverId to toolName
                listOf(UIMessagePart.Text(serverId.toString()))
            }

        val first = createMcpToolDefinition(
            serverId = firstServer,
            serverName = "shared",
            tool = McpTool(name = "search"),
            callTool = callTool,
        )
        val second = createMcpToolDefinition(
            serverId = secondServer,
            serverName = "shared",
            tool = McpTool(name = "search"),
            callTool = callTool,
        )

        assertNotEquals(first.name, second.name)
        listOf(first, second).forEach { registered ->
            assertTrue(registered.name.length <= 64)
            assertTrue(registered.name.matches(Regex("[A-Za-z][A-Za-z0-9_-]*")))
        }
        assertEquals("mcp__shared__search", first.aliases.single())
        assertEquals(first.aliases, second.aliases)

        val args = buildJsonObject { put("query", JsonPrimitive("kotlin")) }
        first.execute(args)
        second.execute(args)

        assertEquals(listOf(firstServer to "search", secondServer to "search"), dispatched)
    }

    @Test
    fun `identifier is deterministic and separates remote tool names on one server`() {
        val server = Uuid.random()
        val first = mcpToolIdentifier(server, "read_file")
        val second = mcpToolIdentifier(server, "search")

        assertEquals(first, mcpToolIdentifier(server, "read_file"))
        assertNotEquals(first, second)
    }
}
