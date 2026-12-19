package me.rerere.rikkahub.data.ai.mcp

import android.app.Application
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class McpOAuthDiscoveryClientTest {
    private val resource = "http://localhost:43127/mcp"
    private val issuer = "http://localhost:43127/issuer"
    private val jsonType = "application/json".toMediaType()

    private fun client(handler: (String) -> Pair<Int, String>) : Pair<McpOAuthDiscoveryClient, MutableList<String>> {
        val requests = mutableListOf<String>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            requests += url
            val (status, body) = handler(url)
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("test")
                .body(body.toResponseBody(jsonType))
                .build()
        }.build()
        return McpOAuthDiscoveryClient(http) to requests
    }

    @Test
    fun protectedResourceMetadataAcceptsExactResourceAndIssuer() = runBlocking {
        val (discovery, _) = client { url ->
            if (url == resource) 404 to "" else 200 to
                """{"resource":"$resource","authorization_servers":["$issuer"],"scopes_supported":["read"]}"""
        }
        val metadata = discovery.discoverProtectedResource(resource)
        assertEquals(resource, metadata.resource)
        assertEquals(listOf(issuer), metadata.authorizationServers)
        assertEquals(listOf("read"), metadata.scopesSupported)
    }

    @Test
    fun protectedResourceMetadataRejectsResourceIdentifierMismatch(): Unit = runBlocking {
        val (discovery, _) = client { url ->
            if (url == resource) 404 to "" else 200 to
                """{"resource":"http://localhost:43127/other","authorization_servers":["$issuer"]}"""
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { discovery.discoverProtectedResource(resource) }
        }
    }

    @Test
    fun authorizationMetadataRejectsIssuerMismatch(): Unit = runBlocking {
        val (discovery, _) = client {
            200 to """{"issuer":"http://localhost:43127/attacker","authorization_endpoint":"$issuer/authorize","token_endpoint":"$issuer/token"}"""
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { discovery.discoverAuthorizationServer(issuer) }
        }
    }

    @Test
    fun authorizationMetadataRejectsInsecureCredentialAndFragmentEndpoints() = runBlocking {
        val cases = listOf(
            """{"issuer":"$issuer","authorization_endpoint":"http://auth.example.com/authorize","token_endpoint":"$issuer/token"}""",
            """{"issuer":"$issuer","authorization_endpoint":"$issuer/authorize","token_endpoint":"https://user:pass@auth.example.com/token"}""",
            """{"issuer":"$issuer","authorization_endpoint":"$issuer/authorize","token_endpoint":"$issuer/token#fragment"}""",
        )
        cases.forEach { payload ->
            val (discovery, _) = client { 200 to payload }
            assertThrows(IllegalStateException::class.java) {
                runBlocking { discovery.discoverAuthorizationServer(issuer) }
            }
        }
    }

    @Test
    fun oidcWellKnownPathForPathIssuerIsDiscovered() = runBlocking {
        val (discovery, requests) = client { url ->
            if (url.endsWith("/issuer/.well-known/openid-configuration")) {
                200 to """{"issuer":"$issuer","authorization_endpoint":"$issuer/authorize","token_endpoint":"$issuer/token"}"""
            } else 404 to ""
        }
        val metadata = discovery.discoverAuthorizationServer(issuer)
        assertEquals(issuer, metadata.issuer)
        assertTrue(requests.any { it.endsWith("/issuer/.well-known/openid-configuration") })
    }

    @Test
    fun metadataRedirectIsNotFollowedToAnotherHost() = runBlocking {
        val (discovery, requests) = client { url ->
            if (url == resource) 404 to ""
            else 302 to """{"location":"https://redirect-attacker.example/metadata"}"""
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { discovery.discoverProtectedResource(resource) }
        }
        assertTrue(requests.none { it.contains("redirect-attacker.example") })
    }
}
