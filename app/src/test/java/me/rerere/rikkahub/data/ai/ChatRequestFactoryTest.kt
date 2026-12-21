package me.rerere.rikkahub.data.ai

import me.rerere.rikkahub.data.ai.a2a.A2aAgentConfig
import me.rerere.rikkahub.data.ai.a2a.A2aSkill
import me.rerere.rikkahub.data.ai.a2a.A2aSkillSelection
import me.rerere.rikkahub.data.ai.a2a.a2aToolName
import me.rerere.rikkahub.data.ai.tools.validateA2aToolNames
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class ChatRequestFactoryTest {
    @Test
    fun `runtime tools include only enabled agents and selected skills`(): Unit {
        val agentId = Uuid.random()
        val disabledAgentId = Uuid.random()
        val agent = A2aAgentConfig(
            id = agentId,
            name = "Research",
            agentCardUrl = "https://research.example/.well-known/agent.json",
            rpcUrl = "https://research.example/rpc",
            skills = listOf(A2aSkill("search", "Search"), A2aSkill("summarize", "Summarize")),
            headers = mapOf("X-Agent-Key" to "secret"),
            bearerToken = "token",
        )
        val disabled = agent.copy(id = disabledAgentId, enabled = false)
        val assistant = Assistant(
            enabledA2aSkills = setOf(
                A2aSkillSelection(agentId, "search"),
                A2aSkillSelection(agentId, "not-present"),
                A2aSkillSelection(disabledAgentId, "search"),
            ),
        )

        val tools = buildA2aTools(Settings(a2aAgents = listOf(agent, disabled)), assistant)

        assertEquals(listOf(a2aToolName(agent.rpcUrl, "search")), tools.map { it.name })
    }

    @Test
    fun `runtime tools are empty when no A2A skill is selected`(): Unit {
        val settings = Settings(
            a2aAgents = listOf(
                A2aAgentConfig(
                    name = "Research",
                    agentCardUrl = "https://research.example/.well-known/agent.json",
                    rpcUrl = "https://research.example/rpc",
                    skills = listOf(A2aSkill("search", "Search")),
                ),
            ),
        )
        assertTrue(buildA2aTools(settings, Assistant()).isEmpty())
    }

    @Test
    fun `A2A names cannot collide with built in or MCP tool names`(): Unit {
        val agentId = Uuid.random()
        val agent = A2aAgentConfig(
            id = agentId,
            name = "Research",
            agentCardUrl = "https://research.example/.well-known/agent.json",
            rpcUrl = "https://research.example/rpc",
            skills = listOf(A2aSkill("search", "Search")),
        )
        val tools = buildA2aTools(
            Settings(a2aAgents = listOf(agent)),
            Assistant(enabledA2aSkills = setOf(A2aSkillSelection(agentId, "search"))),
        )
        var rejected = false
        try {
            validateA2aToolNames(setOf(tools.single().name), tools)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }
}
