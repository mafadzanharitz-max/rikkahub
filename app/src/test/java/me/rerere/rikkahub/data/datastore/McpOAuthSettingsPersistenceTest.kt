package me.rerere.rikkahub.data.datastore

import androidx.datastore.preferences.core.mutablePreferencesOf
import me.rerere.rikkahub.data.ai.mcp.McpCommonOptions
import me.rerere.rikkahub.data.ai.mcp.McpOAuthState
import me.rerere.rikkahub.data.ai.mcp.McpServerConfig
import me.rerere.rikkahub.utils.SecretCipher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Base64
import kotlin.uuid.Uuid

class McpOAuthSettingsPersistenceTest {
    @Before
    fun useJvmTestCipher() {
        SettingsSecretCodec.encrypt = { Base64.getEncoder().encodeToString(it.toByteArray(Charsets.UTF_8)) }
        SettingsSecretCodec.decrypt = { Base64.getDecoder().decode(it).toString(Charsets.UTF_8) }
    }

    @After
    fun restoreProductionCipher() {
        SettingsSecretCodec.encrypt = SecretCipher::encrypt
        SettingsSecretCodec.decrypt = SecretCipher::decrypt
    }

    @Test
    fun populatedMcpOAuthCredentialsAreEncryptedAndRoundTrip() {
        val oauth = McpOAuthState(
            enabled = true,
            clientId = "client-id-sentinel",
            clientSecret = "client-secret-sentinel",
            authorizationEndpoint = "https://auth.example.com/authorize",
            tokenEndpoint = "https://auth.example.com/token",
            authorizationServerIssuer = "https://auth.example.com",
            redirectUri = "http://localhost:52134/oauth/callback",
            scope = "openid mcp",
            accessToken = "access-token-sentinel",
            refreshToken = "refresh-token-sentinel",
            expiresAt = 1_900_000_000_000L,
        )
        val server = McpServerConfig.StreamableHTTPServer(
            id = Uuid.parse("00000000-0000-0000-0000-000000000123"),
            commonOptions = McpCommonOptions(name = "OAuth fixture", oauth = oauth),
            url = "https://mcp.example.com/mcp",
        )
        val settings = Settings(mcpServers = listOf(server))
        val preferences = mutablePreferencesOf().apply { putSettings(settings) }
        val stored = preferences[SettingsStore.MCP_SERVERS]!!

        assertTrue(stored.startsWith("rikkahub-encrypted:v1:"))
        assertFalse(stored.contains("client-secret-sentinel"))
        assertFalse(stored.contains("access-token-sentinel"))
        assertFalse(stored.contains("refresh-token-sentinel"))
        assertEquals(settings.mcpServers, preferences.toSettings().mcpServers)
    }
}
