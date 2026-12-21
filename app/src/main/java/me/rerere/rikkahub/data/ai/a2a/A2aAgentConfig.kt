package me.rerere.rikkahub.data.ai.a2a

import kotlinx.serialization.Serializable
import java.net.URI
import kotlin.uuid.Uuid

/** Persisted discovery metadata and credentials for one remote A2A agent. */
@Serializable
data class A2aAgentConfig(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    val agentCardUrl: String = "",
    val rpcUrl: String = "",
    val enabled: Boolean = true,
    val skills: List<A2aSkill> = emptyList(),
    val description: String = "",
    val version: String = "",
    val streaming: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val bearerToken: String = "",
) {
    fun validate(): A2aAgentConfig {
        require(name.isNotBlank()) { "A2A agent name is required" }
        requireSecureUrl(agentCardUrl, "A2A Agent Card URL")
        requireSecureUrl(rpcUrl, "A2A RPC URL")
        require(skills.all { it.id.isNotBlank() && it.name.isNotBlank() }) {
            "A2A skills are invalid"
        }
        return this
    }

    private fun requireSecureUrl(value: String, label: String) {
        val uri = runCatching { URI(value) }.getOrNull()
        require(
            uri != null && uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null,
        ) { "$label must be a valid HTTPS URL" }
    }
}

@Serializable
data class A2aSkillSelection(
    val agentId: Uuid,
    val skillId: String,
)
