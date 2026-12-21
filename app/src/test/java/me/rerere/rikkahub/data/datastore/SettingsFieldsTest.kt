package me.rerere.rikkahub.data.datastore

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.elementNames
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.ProviderSetting
import me.rerere.asr.ASRProviderSetting
import me.rerere.mediagen.provider.MediaGenerationProviderSetting
import me.rerere.rikkahub.data.ai.a2a.A2aAgentConfig
import me.rerere.rikkahub.data.ai.a2a.A2aSkill
import me.rerere.rikkahub.data.ai.mcp.McpServerConfig
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Lorebook
import me.rerere.rikkahub.data.model.PromptInjection
import me.rerere.rikkahub.data.model.QuickMessage
import me.rerere.rikkahub.data.model.Tag
import me.rerere.rikkahub.data.sync.s3.S3Config
import me.rerere.rikkahub.ui.theme.CustomTheme
import me.rerere.search.SearchCommonOptions
import me.rerere.search.SearchServiceOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.uuid.Uuid

class SettingsFieldsTest {
    @Before
    fun useJvmTestCipher() {
        SettingsSecretCodec.encrypt = { "test:" + it }
        SettingsSecretCodec.decrypt = { it.removePrefix("test:") }
    }

    @After
    fun restoreProductionCipher() {
        SettingsSecretCodec.encrypt = me.rerere.rikkahub.utils.SecretCipher::encrypt
        SettingsSecretCodec.decrypt = me.rerere.rikkahub.utils.SecretCipher::decrypt
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun `every settings property has exactly one field`() {
        val properties = Settings.serializer().descriptor.elementNames.sorted()

        assertEquals(properties, SETTINGS_FIELDS.map { it.property.name }.sorted())
    }

    @Test
    fun `scroll behavior and IM mode serialize through settings`(): Unit {
        val settings = Settings(
            displaySetting = DisplaySetting(
                scrollBehavior = ChatScrollBehavior.PIN,
                enableAutoScroll = false,
                imMode = true,
            )
        )
        val restored = mutablePreferencesOf().apply { putSettings(settings) }.toSettings()

        assertEquals(ChatScrollBehavior.PIN, restored.displaySetting.scrollBehavior)
        assertEquals(ChatScrollBehavior.PIN, restored.displaySetting.effectiveScrollBehavior)
        assertTrue(restored.displaySetting.imMode)
    }

    @Test
    fun `thinking style and chat map swipe defaults serialize`(): Unit {
        assertEquals(ThinkingProcessTextStyle.COMPACT, DisplaySetting().thinkingProcessTextStyle)
        assertTrue(DisplaySetting().enableChatMapSwipe)
        val settings = Settings(displaySetting = DisplaySetting(thinkingProcessTextStyle = ThinkingProcessTextStyle.EXPANDED, enableChatMapSwipe = false))
        val restored = mutablePreferencesOf().apply { putSettings(settings) }.toSettings()
        assertEquals(ThinkingProcessTextStyle.EXPANDED, restored.displaySetting.thinkingProcessTextStyle)
        assertFalse(restored.displaySetting.enableChatMapSwipe)
    }

    @Test
    fun `media preview setting defaults on and serializes`(): Unit {
        assertTrue(DisplaySetting().enableAutoRenderMediaPreview)
        val settings = Settings(displaySetting = DisplaySetting(enableAutoRenderMediaPreview = false))
        val restored = mutablePreferencesOf().apply { putSettings(settings) }.toSettings()
        assertFalse(restored.displaySetting.enableAutoRenderMediaPreview)
    }
    @Test
    fun `settings survive a round trip through preferences`() {
        // 样本里和默认值相同的字段测不出读写是否对得上
        val defaults = emptyPreferences().toSettings()
        assertEquals(
            emptyList<String>(),
            SETTINGS_FIELDS.filterNot { it.changed(defaults, SAMPLE) }.map { it.property.name },
        )

        val preferences = mutablePreferencesOf().apply { putSettings(SAMPLE) }

        assertEquals(SAMPLE, preferences.toSettings())
    }

    // 这里的 key 名和取值就是用户盘上的格式，改动它们等于丢掉已有的设置
    @Test
    fun `stored format stays compatible with existing data`() {
        val stored = mutablePreferencesOf().apply { putSettings(SAMPLE) }.asMap().mapKeys { it.key.name }

        assertEquals(STORED_KEYS, stored.keys)
        assertEquals(false, stored["dynamic_color"])
        assertEquals(9090, stored["web_server_port"])
        assertEquals(1.5f, stored["default_tts_playback_speed"])
        assertEquals(0.9f, stored["auto_compress_threshold"])
        assertEquals("title", stored["title_prompt"])
        assertEquals("00000000-0000-0000-0000-000000000001", stored["chat_model"])
        assertEquals("LOW", stored["fast_model_reasoning_level"])
        assertEquals("""[{"id":"00000000-0000-0000-0000-000000000007","name":"tag"}]""", stored["assistant_tags"])
        assertEquals("""{"resultSize":3}""", stored["search_common"])
        val encryptedA2a = stored["a2a_agents"] as String
        assertTrue(encryptedA2a.startsWith("rikkahub-encrypted:v1:test:"))
    }

    @Test
    fun `legacy sensitive settings are encrypted atomically and migration is idempotent`() {
        val preferences = mutablePreferencesOf(
            SettingsStore.PROVIDERS to "legacy-providers",
            SettingsStore.MCP_SERVERS to "legacy-mcp",
            SettingsStore.A2A_AGENTS to "legacy-a2a",
            SettingsStore.WEB_SERVER_ACCESS_PASSWORD to "legacy-password",
            SettingsStore.NETWORK_SETTING to "legacy-network",
        )

        preferences.encryptLegacySensitiveSettings()
        val encryptedProviders = preferences[SettingsStore.PROVIDERS]
        val encryptedMcp = preferences[SettingsStore.MCP_SERVERS]
        val encryptedA2a = preferences[SettingsStore.A2A_AGENTS]
        val encryptedPassword = preferences[SettingsStore.WEB_SERVER_ACCESS_PASSWORD]
        val encryptedNetwork = preferences[SettingsStore.NETWORK_SETTING]

        assertTrue(encryptedProviders!!.startsWith("rikkahub-encrypted:v1:"))
        assertTrue(encryptedMcp!!.startsWith("rikkahub-encrypted:v1:"))
        assertTrue(encryptedA2a!!.startsWith("rikkahub-encrypted:v1:"))
        assertTrue(encryptedPassword!!.startsWith("rikkahub-encrypted:v1:"))
        assertTrue(encryptedNetwork!!.startsWith("rikkahub-encrypted:v1:"))
        assertEquals("legacy-providers", SettingsSecretCodec.decrypt(encryptedProviders.removePrefix("rikkahub-encrypted:v1:")))
        assertEquals("legacy-mcp", SettingsSecretCodec.decrypt(encryptedMcp.removePrefix("rikkahub-encrypted:v1:")))
        assertEquals("legacy-a2a", SettingsSecretCodec.decrypt(encryptedA2a.removePrefix("rikkahub-encrypted:v1:")))
        assertEquals("legacy-password", SettingsSecretCodec.decrypt(encryptedPassword.removePrefix("rikkahub-encrypted:v1:")))
        assertEquals("legacy-network", SettingsSecretCodec.decrypt(encryptedNetwork.removePrefix("rikkahub-encrypted:v1:")))

        preferences.encryptLegacySensitiveSettings()
        assertEquals(encryptedProviders, preferences[SettingsStore.PROVIDERS])
        assertEquals(encryptedMcp, preferences[SettingsStore.MCP_SERVERS])
        assertEquals(encryptedA2a, preferences[SettingsStore.A2A_AGENTS])
        assertEquals(encryptedPassword, preferences[SettingsStore.WEB_SERVER_ACCESS_PASSWORD])
        assertEquals(encryptedNetwork, preferences[SettingsStore.NETWORK_SETTING])
    }

    @Test
    fun `missing keys read as first launch values`() {
        val settings = emptyPreferences().toSettings()

        assertEquals(DEFAULT_AUTO_MODEL_ID, settings.chatModelId)
        assertEquals(DEFAULT_AUTO_MODEL_ID, settings.fastModelId)
        assertEquals(DEFAULT_AUTO_MODEL_ID, settings.translateModeId)
        assertEquals(DEFAULT_MODE_INJECTIONS, settings.modeInjections)
        assertEquals(DEFAULT_ASSISTANT_ID, settings.assistantId)
        assertEquals(DEFAULT_SYSTEM_TTS_ID, settings.selectedTTSProviderId)
        assertEquals(null, settings.selectedASRProviderId)
        assertEquals(null, settings.memoryModelId)
        assertEquals(true, settings.dynamicColor)
        assertEquals(8080, settings.webServerPort)
    }

    @Test
    fun `unknown reasoning level reads as auto`() {
        val preferences = mutablePreferencesOf(SettingsStore.FAST_MODEL_REASONING_LEVEL to "REMOVED_LEVEL")

        assertEquals(ReasoningLevel.AUTO, preferences.toSettings().fastModelReasoningLevel)
    }

    @Test
    fun `clearing the asr provider removes its key`() {
        val preferences = mutablePreferencesOf().apply { putSettings(SAMPLE) }

        preferences.putSettings(SAMPLE.copy(selectedASRProviderId = null), persisted = SAMPLE)

        assertFalse(SettingsStore.SELECTED_ASR_PROVIDER in preferences)
        assertEquals(null, preferences.toSettings().selectedASRProviderId)
    }

    @Test
    fun `only changed fields are written`() {
        val preferences = mutablePreferencesOf().apply { putSettings(SAMPLE) }
        // 盘上的值故意和已落盘的那份不一致：没变的字段如果也被重写，它就会变回去
        preferences[SettingsStore.TITLE_PROMPT] = "on disk"

        preferences.putSettings(SAMPLE.copy(themeId = "changed"), persisted = SAMPLE)

        assertEquals("changed", preferences[SettingsStore.THEME_ID])
        assertEquals("on disk", preferences[SettingsStore.TITLE_PROMPT])
    }
}

private fun id(n: Int) = Uuid.parse("00000000-0000-0000-0000-%012d".format(n))

// 每个字段都取了和默认值不同的值
private val SAMPLE = Settings(
    dynamicColor = false,
    themeId = "custom",
    customThemes = listOf(CustomTheme(id = "theme", name = "Theme")),
    developerMode = true,
    displaySetting = DisplaySetting(userNickname = "me", enableAutoRenderMediaPreview = false, scrollBehavior = ChatScrollBehavior.PIN, imMode = true),
    conversationDrafts = mapOf("conversation-a" to "draft text"),
    networkSetting = NetworkSetting(userAgent = "agent"),
    favoriteModels = listOf(id(30)),
    chatModelId = id(1),
    fastModelId = id(2),
    fastModelReasoningLevel = ReasoningLevel.LOW,
    memoryModelId = id(6),
    memoryModelReasoningLevel = ReasoningLevel.HIGH,
    imageGenerationModelId = id(3),
    enableAutoTitle = false,
    titlePrompt = "title",
    translateModeId = id(4),
    translatePrompt = "translate",
    translateThinkingBudget = 1024,
    translateTargetLanguage = "ja",
    enableSuggestion = false,
    suggestionPrompt = "suggestion",
    ocrModelId = id(5),
    ocrPrompt = "ocr",
    enableAutoCompress = false,
    autoCompressThreshold = 0.9f,
    assistantId = id(20),
    providers = listOf(ProviderSetting.OpenAI(id = id(31), name = "Provider")),
    assistants = listOf(Assistant(id = id(20), name = "Assistant")),
    assistantTags = listOf(Tag(id = id(7), name = "tag")),
    searchServices = listOf(
        SearchServiceOptions.BingLocalOptions(id = id(21)),
        SearchServiceOptions.BingLocalOptions(id = id(22)),
    ),
    searchCommonOptions = SearchCommonOptions(resultSize = 3),
    searchServiceSelected = 1,
    searchMultiEnabled = true,
    searchMultiServiceIds = listOf(id(21), id(22)),
    mcpServers = listOf(McpServerConfig.SseTransportServer(id = id(8), url = "https://example.com/sse")),
    a2aAgents = listOf(
        A2aAgentConfig(
            id = id(33),
            name = "Research agent",
            agentCardUrl = "https://agent.example/.well-known/agent.json",
            rpcUrl = "https://agent.example/rpc",
            skills = listOf(A2aSkill(id = "research", name = "Research")),
            headers = mapOf("X-Agent-Key" to "header-secret"),
            bearerToken = "a2a-secret-token",
        ),
    ),
    knowledgeEnabled = false,
    knowledgeEmbeddingModelId = id(32),
    webDavConfig = WebDavConfig(url = "https://dav.example.com"),
    s3Config = S3Config(bucket = "backup"),
    uploadS3Config = S3Config(bucket = "upload"),
    mediaGenerationProviders = listOf(MediaGenerationProviderSetting.OpenAI(id = id(9))),
    ttsProviders = DEFAULT_TTS_PROVIDERS.take(1),
    selectedTTSProviderId = id(10),
    defaultTTSPlaybackSpeed = 1.5f,
    asrProviders = listOf(ASRProviderSetting.OpenAIRealtime(id = id(11))),
    selectedASRProviderId = id(11),
    modeInjections = listOf(PromptInjection.ModeInjection(id = id(14), name = "mode")),
    lorebooks = listOf(Lorebook(id = id(12), name = "lorebook")),
    quickMessages = listOf(QuickMessage(id = id(13), title = "hi")),
    webServerEnabled = true,
    webServerPort = 9090,
    webServerJwtEnabled = false,
    webServerAccessPassword = "secret",
    webServerLocalhostOnly = false,
    backupReminderConfig = BackupReminderConfig(enabled = true),
    sponsorAlertDismissedAt = 7,
)

private val STORED_KEYS = setOf(
    "dynamic_color",
    "theme_id",
    "custom_themes",
    "display_setting",
    "network_setting",
    "developer_mode",
    "favorite_models",
    "chat_model",
    "fast_model",
    "fast_model_reasoning_level",
    "memory_model",
    "memory_model_reasoning_level",
    "translate_model",
    "enable_suggestion",
    "enable_auto_title",
    "image_generation_model",
    "title_prompt",
    "translation_prompt",
    "translate_thinking_budget",
    "translate_target_language",
    "suggestion_prompt",
    "ocr_model",
    "ocr_prompt",
    "enable_auto_compress",
    "auto_compress_threshold",
    "providers",
    "select_assistant",
    "assistants",
    "assistant_tags",
    "search_services",
    "search_common",
    "search_selected",
    "search_multi_enabled",
    "search_multi_services",
    "mcp_servers",
    "a2a_agents",
    "knowledge_enabled",
    "knowledge_embedding_model",
    "webdav_config",
    "s3_config",
    "upload_s3_config",
    "media_generation_providers",
    "tts_providers",
    "selected_tts_provider",
    "default_tts_playback_speed",
    "asr_providers",
    "selected_asr_provider",
    "web_server_enabled",
    "web_server_port",
    "web_server_jwt_enabled",
    "web_server_access_password",
    "web_server_localhost_only",
    "mode_injections",
    "lorebooks",
    "quick_messages",
    "backup_reminder_config",
    "sponsor_alert_dismissed_at",
    "conversation_drafts",
)
