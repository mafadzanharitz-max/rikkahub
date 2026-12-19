package me.rerere.rikkahub.data.ai.mcp

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import me.rerere.oauth.OAuthAuthorizationLauncher
import me.rerere.oauth.OAuthHttpClient
import me.rerere.oauth.OAuthLoopbackCallbackServer
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsSecretCodec
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.putSettings
import me.rerere.rikkahub.utils.SecretCipher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.uuid.Uuid

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class McpOAuthRefreshCoordinatorTest {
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

    private data class Fixture(
        val config: McpServerConfig,
        val store: SettingsStore,
        val diskScope: CoroutineScope,
        val appScope: AppScope,
        val directory: File,
        val coordinator: McpOAuthCoordinator,
    ) {
        fun close() {
            appScope.cancel()
            diskScope.cancel()
            directory.deleteRecursively()
        }
    }

    private fun tokenClient(
        onRequest: () -> Unit = {},
        beforeResponse: () -> Unit = {},
    ): OAuthHttpClient {
        val jsonType = "application/json".toMediaType()
        return OAuthHttpClient(
            OkHttpClient.Builder().addInterceptor { chain ->
                onRequest()
                beforeResponse()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"access_token":"rotated-access","expires_in":3600}""".toResponseBody(jsonType))
                    .build()
            }.build()
        )
    }

    private suspend fun fixture(http: OAuthHttpClient): Fixture {
        val directory = Files.createTempDirectory("mcp-oauth-refresh-test").toFile()
        val diskScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val appScope = AppScope()
        val oauth = McpOAuthState(
            enabled = true,
            clientId = "client-id",
            clientSecret = "client-secret",
            tokenEndpoint = "https://auth.example.com/token",
            accessToken = "expired-access",
            refreshToken = "original-refresh",
            expiresAt = 1L,
        )
        val config = McpServerConfig.StreamableHTTPServer(
            id = Uuid.parse("00000000-0000-0000-0000-000000000321"),
            commonOptions = McpCommonOptions(name = "refresh fixture", oauth = oauth),
            url = "https://mcp.example.com/mcp",
        )
        val disk: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = diskScope) {
            File(directory, "settings.preferences_pb")
        }
        disk.edit { it.putSettings(Settings(mcpServers = listOf(config))) }
        val store = SettingsStore(disk, diskScope)
        store.awaitLoaded()
        val coordinator = McpOAuthCoordinator(
            settingsStore = store,
            appScope = appScope,
            oauthClient = http,
            discoveryClient = McpOAuthDiscoveryClient(OkHttpClient()),
            callbackServer = OAuthLoopbackCallbackServer(),
            authorizationLauncher = OAuthAuthorizationLauncher { _, _ -> },
            updateStatus = { _, _ -> },
        )
        return Fixture(config, store, diskScope, appScope, directory, coordinator)
    }

    @Test
    fun rotatedAccessTokenRetainsRefreshTokenWhenResponseOmitsReplacement(): Unit = runBlocking {
        val f = fixture(tokenClient())
        try {
            f.coordinator.ensureFreshToken(f.config)
            val updated = f.store.settingsFlow.value.mcpServers.single().commonOptions.oauth!!
            assertEquals("rotated-access", updated.accessToken)
            assertEquals("original-refresh", updated.refreshToken)
        } finally {
            f.close()
        }
    }

    @Test
    fun concurrentRefreshCallsShareOneRefreshRequest(): Unit = runBlocking {
        val requestCount = AtomicInteger()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val http = tokenClient(
            onRequest = { requestCount.incrementAndGet() },
            beforeResponse = {
                entered.countDown()
                check(release.await(5, TimeUnit.SECONDS)) { "test did not release refresh response" }
            },
        )
        val f = fixture(http)
        try {
            val first = async(Dispatchers.IO) { f.coordinator.ensureFreshToken(f.config) }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val second = async(Dispatchers.IO) { f.coordinator.ensureFreshToken(f.config) }
            release.countDown()
            first.await()
            second.await()
            assertEquals(1, requestCount.get())
        } finally {
            release.countDown()
            f.close()
        }
    }

    @Test
    fun disablingServerDuringRefreshPreventsLateCredentialPersistence(): Unit = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val f = fixture(
            tokenClient(
                beforeResponse = {
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS)) { "test did not release refresh response" }
                }
            )
        )
        try {
            val refresh = async(Dispatchers.IO) { f.coordinator.ensureFreshToken(f.config) }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            f.store.update { settings ->
                settings.copy(
                    mcpServers = settings.mcpServers.map {
                        it.clone(commonOptions = it.commonOptions.copy(enable = false))
                    }
                )
            }
            release.countDown()
            refresh.await()
            val current = f.store.settingsFlow.value.mcpServers.single()
            assertFalse(current.commonOptions.enable)
            assertEquals("expired-access", current.commonOptions.oauth?.accessToken)
            assertEquals("original-refresh", current.commonOptions.oauth?.refreshToken)
        } finally {
            release.countDown()
            f.close()
        }
    }
}
