package me.rerere.rikkahub.data.ai.a2a

import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.Uuid

class A2aAgentConfigTest {
    private fun validAgent() = A2aAgentConfig(
        id = Uuid.parse("00000000-0000-0000-0000-000000000001"),
        name = "Research Agent",
        agentCardUrl = "https://agent.example/.well-known/agent.json",
        rpcUrl = "https://agent.example/rpc",
        skills = listOf(A2aSkill(id = "search", name = "Search")),
    )

    @Test
    fun validatesSecureAgentConfiguration() {
        val agent = validAgent()
        assertEquals(agent, agent.validate())
    }

    @Test
    fun rejectsInsecureAgentCardUrl() {
        val invalid = validAgent().copy(agentCardUrl = "http://agent.example/agent.json")
        assertTrue(runCatching { invalid.validate() }.isFailure)
    }

    @Test
    fun settingsCanAddEditAndRemoveAnAgent() {
        val agent = validAgent()
        val initial = Settings()
        val added = initial.copy(a2aAgents = initial.a2aAgents + agent)
        assertEquals(listOf(agent), added.a2aAgents)

        val editedAgent = agent.copy(name = "Updated Research Agent", enabled = false)
        val edited = added.copy(a2aAgents = added.a2aAgents.map {
            if (it.id == agent.id) editedAgent else it
        })
        assertEquals(editedAgent, edited.a2aAgents.single())

        val removed = edited.copy(a2aAgents = edited.a2aAgents.filterNot { it.id == agent.id })
        assertTrue(removed.a2aAgents.isEmpty())
    }

    @Test
    fun assistantCanToggleA2aSkillByAgentAndSkillId() {
        val selection = A2aSkillSelection(
            agentId = Uuid.parse("00000000-0000-0000-0000-000000000001"),
            skillId = "search",
        )
        val assistant = Assistant()
        val enabled = assistant.copy(enabledA2aSkills = assistant.enabledA2aSkills + selection)
        assertTrue(selection in enabled.enabledA2aSkills)

        val disabled = enabled.copy(enabledA2aSkills = enabled.enabledA2aSkills - selection)
        assertFalse(selection in disabled.enabledA2aSkills)
        assertEquals(assistant.enabledA2aSkills, disabled.enabledA2aSkills)
    }
}
