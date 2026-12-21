package me.rerere.oauth

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

class McpOAuthHttpContractTest {
    private val jsonType = "application/json".toMediaType()

    @Test
    fun generatedPkceVerifierAndS256ChallengeAreCryptographicallyConsistent() {
        val pkce = OAuthHttpClient(OkHttpClient()).generatePkce()
        assertTrue(pkce.verifier.length in 43..128)
        assertTrue(pkce.verifier.matches(Regex("[A-Za-z0-9._~-]+")))
        val expected = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(pkce.verifier.toByteArray(Charsets.US_ASCII))
        )
        assertEquals(expected, pkce.challenge)
    }

    @Test
    fun authorizationCodeExchangeSendsVerifierAndResourceInFormBody() = runBlocking {
        var captured: Request? = null
        val client = OAuthHttpClient(OkHttpClient.Builder().addInterceptor { chain ->
            captured = chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body("""{"access_token":"access-value","refresh_token":"refresh-value","expires_in":3600}""".toResponseBody(jsonType))
                .build()
        }.build())

        val token = client.exchangeAuthorizationCode(
            OAuthHttpClient.AuthorizationCodeTokenRequest(
                tokenEndpoint = "https://auth.example.com/token",
                clientId = "client-id",
                clientSecret = "client-secret",
                code = "authorization-code",
                codeVerifier = "pkce-verifier",
                redirectUri = "http://localhost:52134/oauth/callback",
                resources = listOf("https://mcp.example.com"),
            )
        )

        val body = Buffer().also { captured!!.body!!.writeTo(it) }.readUtf8()
        assertTrue(body.contains("grant_type=authorization_code"))
        assertTrue(body.contains("code=authorization-code"))
        assertTrue(body.contains("code_verifier=pkce-verifier"))
        assertTrue(body.contains("client_secret=client-secret"))
        assertTrue(body.contains("resource=https%3A%2F%2Fmcp.example.com"))
        assertEquals("access-value", token.accessToken)
        assertEquals("refresh-value", token.refreshToken)
    }

    @Test
    fun tokenEndpointRedirectDoesNotIssueSecondRequest() = runBlocking {
        val requests = AtomicInteger()
        val client = OAuthHttpClient(OkHttpClient.Builder().addInterceptor { chain ->
            requests.incrementAndGet()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(307).message("Temporary Redirect")
                .header("Location", "https://attacker.example/collect")
                .body("redirect".toResponseBody(jsonType)).build()
        }.build())

        val error = runCatching {
            client.refreshToken(
                OAuthHttpClient.RefreshTokenRequest(
                    tokenEndpoint = "https://auth.example.com/token",
                    clientId = "client",
                    refreshToken = "sensitive-refresh-token",
                )
            )
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertEquals(1, requests.get())
    }

    @Test
    fun tokenEndpointErrorDoesNotExposeCredentialEchoedByServer() = runBlocking {
        val secret = "do-not-leak-refresh-token"
        val client = OAuthHttpClient(OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(400).message("Bad Request")
                .body("""{"error":"invalid_grant","debug":"$secret"}""".toResponseBody(jsonType))
                .build()
        }.build())

        val error = runCatching {
            client.refreshToken(
                OAuthHttpClient.RefreshTokenRequest(
                    tokenEndpoint = "https://auth.example.com/token",
                    clientId = "client",
                    refreshToken = secret,
                )
            )
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertFalse(error!!.message.orEmpty().contains(secret))
        assertTrue(error.message.orEmpty().contains("HTTP 400"))
    }
}
