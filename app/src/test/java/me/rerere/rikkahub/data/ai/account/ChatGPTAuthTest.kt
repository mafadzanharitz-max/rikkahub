package me.rerere.rikkahub.data.ai.account

import me.rerere.ai.provider.ChatGPTRegistration
import me.rerere.ai.provider.OAuthCredential
import me.rerere.ai.provider.ProviderSetting
import me.rerere.oauth.OAuthHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGPTAuthTest {
    @Test
    fun `authorization request matches the upstream Codex OAuth contract`() {
        val oauth = OAuthHttpClient(okhttp3.OkHttpClient())
        val request = ChatGPTAuth.authorizationRequest(
            pkce = OAuthHttpClient.Pkce("verifier", "challenge"),
            state = "s",
            redirectUri = "http://127.0.0.1:1455/auth/callback",
        )
        val url = oauth.buildAuthorizationUrl(request)
        assertEquals(
            "https://auth.openai.com/oauth/authorize?response_type=code" +
                "&client_id=app_EMoamEEZ73f0CkXaXp7hrann" +
                "&redirect_uri=http%3A%2F%2F127.0.0.1%3A1455%2Fauth%2Fcallback" +
                "&code_challenge=challenge&code_challenge_method=S256&state=s" +
                "&scope=openid%20profile%20email%20offline_access" +
                "&id_token_add_organizations=true&codex_cli_simplified_flow=true&originator=codex_cli_rs",
            url,
        )
        assertEquals(1455, ChatGPTAuth.CALLBACK_PORT)
        assertEquals("/auth/callback", ChatGPTAuth.CALLBACK_PATH)
    }

    @Test
    fun `authorization code exchange uses Codex endpoint without SIWC resource`() {
        val request = OAuthHttpClient.AuthorizationCodeTokenRequest(
            tokenEndpoint = ChatGPTAuth.CODEX_TOKEN_ENDPOINT,
            clientId = ChatGPTAuth.CODEX_CLIENT_ID,
            code = "code",
            codeVerifier = "verifier",
            redirectUri = "http://127.0.0.1:1455/auth/callback",
        )
        assertEquals("https://auth.openai.com/oauth/token", request.tokenEndpoint)
        assertEquals("app_EMoamEEZ73f0CkXaXp7hrann", request.clientId)
        assertTrue(request.resources.isEmpty())
        assertFalse(request.includeSafeErrorDetails)
    }

    @Test
    fun `refresh request retains the locked legacy SIWC contract`() {
        val request = ChatGPTAuth.refreshRequest("refresh", "oaiapp_issued")
        assertEquals(OAuthHttpClient.TokenEncoding.FORM, request.encoding)
        assertEquals("oaiapp_issued", request.clientId)
        assertEquals(ChatGPTAuth.TOKEN_ENDPOINT, request.tokenEndpoint)
        assertEquals(listOf(ChatGPTAuth.RESOURCE), request.resources)
        assertEquals(null, request.scope)
    }

    @Test
    fun `credential creation extracts verified Codex account metadata without required scope`() {
        val token = OAuthHttpClient.TokenResponse(
            accessToken = "access", refreshToken = "refresh", idToken = "id-token",
            expiresIn = 3600, scope = null,
        )
        val identity = ChatGPTAuth.VerifiedIdentity(
            subject = "subject-1", email = "person@example.com", idToken = "id-token",
            accountId = "account-1", plan = "plus",
        )
        val credential = ChatGPTAuth.toCredential(token, identity, null, now = 1000L)
        assertEquals(ChatGPTAuth.CODEX_CLIENT_ID, credential.oauthClientId)
        assertEquals("subject-1", credential.subject)
        assertEquals("https://auth.openai.com", credential.issuer)
        assertEquals("account-1", credential.accountId)
        assertEquals("plus", credential.plan)
        assertEquals(3_601_000L, credential.expiresAt)
        assertTrue(credential.grantedScopes.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `credential creation rejects account subject switch`() {
        ChatGPTAuth.toCredential(
            OAuthHttpClient.TokenResponse(accessToken = "access"),
            ChatGPTAuth.VerifiedIdentity("new-subject", null, "id"),
            OAuthCredential(accessToken = "old", oauthClientId = "legacy-client", subject = "old-subject"),
        )
    }

    @Test
    fun `stale UI edits preserve signed out registration metadata`() {
        val registration = ChatGPTRegistration(
            clientId = "oaiapp_issued", issuer = ChatGPTAuth.ISSUER,
            subject = "verified-subject", email = "person@example.com",
        )
        val stored = ProviderSetting.ChatGPT(registration = registration)
        val edited = stored.copy(name = "Renamed", registration = null)
        val merged = edited.preserveCredential(stored) as ProviderSetting.ChatGPT
        assertEquals("Renamed", merged.name)
        assertEquals(registration, merged.registration)
    }

    @Test
    fun `identity token verifier validates RS256 signature and Codex account claims without nonce`() {
        val fixture = IdentityTokenFixture()
        val verified = ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(nonce = null), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L,
        )
        assertEquals("subject-1", verified.subject)
        assertEquals("person@example.com", verified.email)
        assertEquals("account-1", verified.accountId)
        assertEquals("plus", verified.plan)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects a tampered signature`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(fixture.token(tamperSignature = true), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects unknown signing key`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(fixture.token(kid = "unknown"), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects wrong issuer`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(fixture.token(issuer = "https://attacker.example"), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects wrong audience`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(fixture.token(audience = "\"other-client\""), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier requires authorized party for multiple audiences`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(
            fixture.token(audience = """["app_EMoamEEZ73f0CkXaXp7hrann","other"]""", authorizedParty = "other"),
            fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L,
        )
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects expired token`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(fixture.token(expiry = 999L), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects nonce mismatch when expected`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(fixture.token(nonce = "nonce-1"), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, "wrong", 1_000L)
    }

    @Test(expected = Exception::class)
    fun `identity token verifier rejects unsupported algorithm`() {
        val fixture = IdentityTokenFixture()
        ChatGPTAuth.verifyIdTokenWithJwks(fixture.token(algorithm = "none"), fixture.jwks, ChatGPTAuth.CODEX_CLIENT_ID, null, 1_000L)
    }

    private class IdentityTokenFixture {
        private val keyPair = java.security.KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        private val publicKey = keyPair.public as java.security.interfaces.RSAPublicKey
        private val encoder = java.util.Base64.getUrlEncoder().withoutPadding()
        private fun encode(value: ByteArray) = encoder.encodeToString(value)
        private fun unsigned(value: java.math.BigInteger) =
            value.toByteArray().let { if (it.first() == 0.toByte()) it.copyOfRange(1, it.size) else it }

        val jwks = """{"keys":[{"kty":"RSA","kid":"key-1","n":"${encode(unsigned(publicKey.modulus))}","e":"${encode(unsigned(publicKey.publicExponent))}"}]}"""

        fun token(
            kid: String = "key-1",
            algorithm: String = "RS256",
            issuer: String = ChatGPTAuth.ISSUER,
            audience: String = "\"app_EMoamEEZ73f0CkXaXp7hrann\"",
            authorizedParty: String? = null,
            expiry: Long = 2_000L,
            nonce: String? = null,
            tamperSignature: Boolean = false,
        ): String {
            val header = """{"alg":"$algorithm","kid":"$kid"}"""
            val claims = """{"iss":"$issuer","aud":$audience${authorizedParty?.let { ",\"azp\":\"$it\"" } ?: ""},"exp":$expiry${nonce?.let { ",\"nonce\":\"$it\"" } ?: ""},"sub":"subject-1","email":"person@example.com","https://api.openai.com/auth":{"chatgpt_account_id":"account-1","chatgpt_plan_type":"plus"}}"""
            val signingInput = "${encode(header.toByteArray())}.${encode(claims.toByteArray())}"
            val signer = java.security.Signature.getInstance("SHA256withRSA").apply {
                initSign(keyPair.private)
                update(signingInput.toByteArray(Charsets.US_ASCII))
            }
            val signature = signer.sign().also { if (tamperSignature) it[0] = (it[0].toInt() xor 1).toByte() }
            return "$signingInput.${encode(signature)}"
        }
    }

    @Test
    fun `only invalid grant is retried once`() {
        assertTrue(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_grant", false))
        assertFalse(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_grant", true))
        assertFalse(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_client", false))
        assertFalse(ChatGPTAuth.shouldRetryAuthorizationCodeExchange("invalid_request", false))
    }
}
